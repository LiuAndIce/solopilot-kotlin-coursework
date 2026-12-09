import argparse
from pathlib import Path

from playwright.sync_api import sync_playwright


parser = argparse.ArgumentParser(description='Test the English speaking site using a synthetic microphone (16 kHz WAV).')
parser.add_argument('wav', type=Path)
parser.add_argument('--url', default='https://solopilot.qirin.love/')
parser.add_argument('--cloud', action='store_true', help='Require real cloud transcription and chat, and site-generated audio.')
args = parser.parse_args()
with sync_playwright() as runner:
    browser = runner.chromium.launch(channel='chrome', args=['--use-fake-device-for-media-stream', '--use-fake-ui-for-media-stream', f'--use-file-for-fake-audio-capture={args.wav.resolve()}'])
    page = browser.new_page(permissions=['microphone'], viewport={'width': 390, 'height': 800})
    page.goto(args.url, wait_until='networkidle')
    page.locator('#recorder').click()
    page.get_by_role('button', name='结束录音').wait_for()
    page.wait_for_timeout(2700)
    page.locator('#recorder').click()
    page.wait_for_function("!document.getElementById('choose').disabled && !document.getElementById('review').hidden", timeout=65000)
    print('Transcription state:', page.locator('#notice').inner_text())
    if args.cloud:
        assert '云端转写' in page.locator('#notice').inner_text()
        transcript = page.locator('#confirmed').input_value()
        print('Cloud transcript:', transcript)
        assert 'rice' in transcript.lower(), transcript
    page.locator('#confirmed').fill('I would like some rice please')
    page.locator('#choose').click()
    page.get_by_role('button', name='rice', exact=True).click()
    page.get_by_role('button', name='听 rice', exact=True).wait_for(timeout=45000)
    print('Audio feedback:', page.locator('#feedback').inner_text())
    if args.cloud:
        with page.expect_response(lambda response: response.url.endswith('/api/speak'), timeout=40000) as speech:
            page.get_by_role('button', name='听 rice', exact=True).click()
        assert speech.value.ok and speech.value.headers.get('content-type') == 'audio/wav' and speech.value.body().startswith(b'RIFF')
        print('Word audio bytes:', len(speech.value.body()))
        assert len(speech.value.body()) > 100
        page.locator('#send').click()
        page.get_by_text('AI 陪练', exact=True).wait_for(timeout=40000)
        print('Cloud reply:', page.locator('#log p').last.inner_text())
    assert page.evaluate('document.documentElement.scrollWidth <= innerWidth')
    browser.close()
