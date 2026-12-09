from pathlib import Path
from playwright.sync_api import sync_playwright

root = Path(__file__).resolve().parents[1]
assets = root / 'report-assets'
assets.mkdir(exist_ok=True)
with sync_playwright() as runner:
    browser = runner.chromium.launch(channel='chrome')
    page = browser.new_page(viewport={'width': 390, 'height': 800}, device_scale_factor=1.5)
    errors = []
    page.on('pageerror', lambda error: errors.append(str(error)))
    page.goto((root / 'android/app/src/main/assets/index.html').as_uri())
    for view in ['desk', 'voice', 'notes', 'studio', 'chat', 'settings']:
        page.locator(f'[data-page={view}]').click()
        assert page.locator('h1').is_visible()
        assert page.evaluate('document.documentElement.scrollWidth<=innerWidth')
        if view in ['desk', 'voice']:
            page.screenshot(path=str(assets / f'{view}.png'))
        if view == 'voice':
            page.locator('#scene').select_option('2')
            page.locator('#next').click()
            assert 'Shipping is billed separately.' in page.locator('.stage').inner_text()
            page.locator('#mic').click()
            assert '界面预览' in page.locator('#notice').inner_text()
        if view == 'notes':
            page.locator('#query').fill('缺货')
            assert '没有匹配' in page.locator('#entries').inner_text()
        if view == 'settings':
            assert page.locator('[name=key]').input_value()==''
    assert not errors, errors
    browser.close()
    print('Six mobile views, navigation, scenarios, unsupported recording, filter and empty key: PASS')
