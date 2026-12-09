import argparse
from pathlib import Path

from playwright.sync_api import sync_playwright


parser = argparse.ArgumentParser(description='Test the English speaking site using a synthetic microphone (16 kHz WAV).')
parser.add_argument('wav', type=Path)
parser.add_argument('--url', default='https://solopilot.qirin.love/')
args = parser.parse_args()
with sync_playwright() as runner:
    browser = runner.chromium.launch(channel='chrome', args=['--use-fake-device-for-media-stream', '--use-fake-ui-for-media-stream', f'--use-file-for-fake-audio-capture={args.wav.resolve()}'])
    page = browser.new_page(permissions=['microphone'], viewport={'width': 390, 'height': 800})
    page.goto(args.url)
    page.locator('#recorder').click()
    page.get_by_role('button', name='结束录音').wait_for()
    page.wait_for_timeout(2100)
    page.locator('#recorder').click()
    page.wait_for_function("!document.getElementById('choose').disabled && !document.getElementById('review').hidden", timeout=65000)
    print('Transcription state:', page.locator('#notice').inner_text())
    page.locator('#confirmed').fill('I would like some rice please')
    page.locator('#choose').click()
    page.get_by_role('button', name='rice', exact=True).click()
    page.get_by_role('button', name='听 rice', exact=True).wait_for(timeout=45000)
    print('Audio feedback:', page.locator('#feedback').inner_text())
    assert page.evaluate('document.documentElement.scrollWidth <= innerWidth')
    browser.close()
