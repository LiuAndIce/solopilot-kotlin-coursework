import base64
import io
import itertools
import json
import math
import re
import struct
import tempfile
import wave
from http.server import BaseHTTPRequestHandler, HTTPServer
from pathlib import Path

from pocketsphinx import Decoder, get_model_path


def decode(decoder, samples):
    decoder.start_utt()
    decoder.process_raw(samples, False, True)
    decoder.end_utt()
    return [(item.word, item.start_frame, item.end_frame) for item in decoder.seg() or []]


def read_wave(audio):
    with wave.open(io.BytesIO(audio)) as stream:
        if (stream.getframerate(), stream.getsampwidth(), stream.getnchannels()) != (16000, 2, 1) or not 4000 <= stream.getnframes() <= 320000:
            raise ValueError('audio format')
        return stream.readframes(stream.getnframes())


def recognize(audio):
    samples = read_wave(audio)
    patterns = ['(i would like | can i have | could i have | i want) [some | a | the] (rice | ice | rise | water | tea | chicken | coffee | fish | soup | menu) [please]',
                '(a glass of | a cup of) (ice | water | tea | coffee) [please]', 'for here [please] | to go [please] | no thank you | yes please',
                'here is my passport | sure here you are | i have (one bag | two bags | no bags) | i would like (an aisle | a window) seat | i am here for a short holiday',
                'i am a student | i am a careful and curious learner | i want to grow through real projects | i enjoy working with people | i worked on a team project']
    vocabulary = set(re.findall('[a-z]+', ' '.join(patterns)))
    dictionary = Path(get_model_path()) / 'en-us/cmudict-en-us.dict'
    with tempfile.NamedTemporaryFile(mode='w+', encoding='utf-8', suffix='.dict') as compact:
        with dictionary.open(encoding='utf-8') as entries:
            for line in entries:
                if line.split(' ', 1)[0].split('(')[0] in vocabulary:
                    compact.write(line)
        compact.flush()
        decoder = Decoder(lm=None, dict=compact.name, loglevel='ERROR')
    decoder.add_jsgf_string('practice', '#JSGF V1.0; grammar practice; public <turn> = ' + ' | '.join('('+pat+')' for pat in patterns) + ';')
    decoder.activate_search('practice')
    decode(decoder, samples)
    best = decoder.hyp()
    if not best or not best.hypstr.strip():
        return {'text': '', 'alternatives': []}
    words = best.hypstr.split()
    choices = {}
    for other in itertools.islice(decoder.nbest() or [], 16):
        parts = other.hypstr.split()
        if len(parts) != len(words):
            continue
        diffs = [index for index, word in enumerate(parts) if word != words[index]]
        if len(diffs) == 1:
            index = diffs[0]
            choices.setdefault(index, set()).add(parts[index])
    return {'text': best.hypstr, 'alternatives': [{'index': pos, 'choices': [words[pos], *sorted(opts)[:2]]} for pos, opts in list(choices.items())[:3]]}


def analyze(data):
    samples = read_wave(base64.b64decode(data['wav'], validate=True))
    words = re.findall(r"[a-z]+(?:'[a-z]+)?", data['text'].lower())
    index = data['index']
    if not 0 <= index < len(words) <= 60 or len(samples) < 8000:
        raise ValueError('invalid transcript')
    unclear = {'status': 'uncertain', 'word': words[index], 'message': '原声不足以可靠对齐，请回听或重说。'}
    energy = sum(value * value for value, in struct.iter_unpack('<h', samples)) / (len(samples) // 2)
    if math.sqrt(energy) < 100:
        return unclear
    aligner = Decoder(lm=None, loglevel='ERROR')
    expected = aligner.lookup_word(words[index])
    if not expected or any(not aligner.lookup_word(word) for word in words):
        return unclear
    aligner.set_align_text(' '.join(words))
    spans = [seg for seg in decode(aligner, samples) if seg[0] not in ('<sil>', '<s>', '</s>')]
    if [seg[0] for seg in spans] != words:
        return unclear
    _, start, end = spans[index]
    del aligner
    if end - start < 10:
        return unclear
    phones = Decoder(allphone=str(Path(get_model_path()) / 'en-us/en-us-phone.lm.bin'), loglevel='ERROR')
    observed = [name for name, _, _ in decode(phones, samples[max(0, start - 3)*320:(end+4)*320]) if name not in ('SIL', '+NSN+', '+SPN+')]
    if not observed:
        return unclear
    return {'status': 'comparison', 'word': words[index], 'start': start / 100, 'end': (end+1) / 100,
            'expected': expected, 'observed': ' '.join(observed),
            'message': '音素序列相符。' if expected.split() == observed else '两组音素有差异；请对照试听，模型也可能听错。'}


class Handler(BaseHTTPRequestHandler):
    def do_POST(self):
        code = 200
        try:
            length = int(self.headers.get('Content-Length', 0))
            if self.path not in ('/api/phones','/api/offline-transcribe') or self.headers.get('Origin') != 'https://solopilot.qirin.love' or not 0 < length <= 900000:
                raise ValueError('invalid request')
            payload = self.rfile.read(length)
            result = recognize(payload) if self.path.endswith('transcribe') else analyze(json.loads(payload))
        except (ValueError, KeyError, TypeError, IndexError, wave.Error, EOFError, RuntimeError):
            code, result = 400, {'error': '无法分析该片段，请核对英文转写或重新录音。'}
        payload = json.dumps(result, ensure_ascii=False).encode()
        self.send_response(code)
        self.send_header('Content-Type', 'application/json; charset=utf-8')
        self.send_header('Content-Length', str(len(payload)))
        self.send_header('Cache-Control', 'no-store')
        self.end_headers()
        self.wfile.write(payload)


if __name__ == '__main__':
    HTTPServer(('0.0.0.0', 18774), Handler).serve_forever()
