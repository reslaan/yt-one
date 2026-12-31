"""The app's own buttons over a video (assets/deck.js), on a page made like YouTube's for phones."""
import os, re, sys
from playwright.sync_api import sync_playwright
OLD = open('test/shield_test.py').read()
MOCK = re.search(r'MOCK = """(.*?)"""', OLD, re.S).group(1).replace('\\\\', '\\')
SRC = open('assets/shield.js').read().replace('/*voice.js*/', open('assets/voice.js').read()).replace('/*deck.js*/', open('assets/deck.js').read())
VIDEO = open('build/v.webm', 'rb').read()
PAGE = """<!doctype html><meta charset=utf-8><meta name=viewport content="width=device-width,initial-scale=1"><title>رحلة إلى جبال السودة - YouTube</title><body style="margin:0;background:#0f0f0f;color:#fff">
<div style="height:48px">YouTube</div><div id=player-container-id style="position:sticky;top:0;width:100%;height:225px;background:#000"><div id=movie_player style="width:100%;height:100%"><video id=v style="position:absolute;width:100%;height:100%" loop></video></div>
<div id=player-control-container style="position:absolute;inset:0"><div id=player-control-overlay style="position:absolute;inset:0"><button id=theirs style="position:absolute;left:180px;top:90px;width:44px;height:44px">x</button><button class=fullscreen-icon id=fs style="position:absolute;right:0;bottom:0;width:44px;height:44px">f</button></div></div></div>
<h3>under it</h3><div style="height:1500px"></div>
<script>var S=1,T={},R=1;Object.assign(movie_player,{getPlayerState:()=>S,getOption:(m,n)=>n==='track'?T:[],setOption:(m,n,x)=>{T=x;(window.set=window.set||[]).push(x)},loadModule:()=>{},setPlaybackRate:x=>{R=x},getPlayerResponse:()=>({videoDetails:{videoId:'aaaaaaaaaa1',title:'x'},captions:window.CC?{playerCaptionsTracklistRenderer:{captionTracks:window.CC}}:undefined}),nextVideo:()=>{window.nexted=1}});
theirs.onclick=()=>{window.theirs1=1};document.getElementById('player-control-container').onclick=()=>{window.toYouTube=(window.toYouTube||0)+1};fs.onclick=()=>{window.asked=1;document.getElementById('player-container-id').requestFullscreen()}</script>"""
out = 'build/shots'; os.makedirs(out, exist_ok=True)
with sync_playwright() as p:
    b = p.chromium.launch(executable_path=os.environ.get('CHROME', '/usr/bin/google-chrome'), args=['--no-sandbox', '--autoplay-policy=no-user-gesture-required'])
    errs = []
    def page(conf=None, path='/watch?v=aaaaaaaaaa1', w=400, h=830, before=''):
        c = b.new_context(viewport={'width': w, 'height': h}, has_touch=True); g = c.new_page(); g.set_default_timeout(4000); g.on('pageerror', lambda e: errs.append(str(e)))
        def serve(r):
            if 'v.webm' in r.request.url: r.fulfill(body=VIDEO, content_type='video/webm')
            else: r.fulfill(body=PAGE, content_type='text/html', headers={'content-security-policy': "require-trusted-types-for 'script'"})
        c.route('**/*', serve); import json
        g.add_init_script('window.__tube=1;window.__conf=' + json.dumps(dict({'deck': True, 'arabic': True, 'captions': 'off'}, **(conf or {}))) + ';' + MOCK + SRC)
        g.goto('https://m.youtube.com' + path); g.evaluate(before or '1'); g.evaluate("fetch('/v.webm').then(r=>r.blob()).then(b=>{v.src=URL.createObjectURL(b);return v.play()})"); g.wait_for_timeout(700); return g
    IN = "document.querySelector('[data-dera-deck-box]')"
    face = lambda g: g.evaluate(f"{IN}?{IN}.shadowRoot.querySelector('.up')!==null:null")
    there = lambda g: g.evaluate(f"!!{IN}&&!{IN}.hidden")
    but = lambda g, name: g.locator(f'[data-dera-deck-box] button[aria-label="{name}"]')
    def shot(g, n): g.wait_for_timeout(250); g.screenshot(path=f'{out}/{n}.png')
    # it lies on the video, YouTube's own can't be seen or touched, and nothing covers the picture until it is touched
    g = page(); ev = g.evaluate; assert there(g) and face(g) is False and ev('__decked') == [True]
    assert ev(f"(()=>{{var a={IN}.getBoundingClientRect(),b=movie_player.getBoundingClientRect();return [a.left-b.left,a.top-b.top,a.width-b.width,a.height-b.height].every(x=>Math.abs(x)<1)}})()"), 'its place'
    assert ev("getComputedStyle(theirs).visibility") == 'hidden'; shot(g, 'deck_rest')
    g.mouse.click(200, 90); assert face(g) and ev('window.toYouTube') is None and not ev('v.paused'); shot(g, 'deck_up')
    small = ev(f"[...{IN}.shadowRoot.querySelectorAll('button')].filter(b=>b.offsetWidth<44||b.offsetHeight<44||!b.ariaLabel).length"); assert small == 0
    assert ev(f"[...{IN}.shadowRoot.querySelectorAll('button')].every(b=>!b.textContent)"), 'icons only'
    g.mouse.click(200, 90); assert face(g) is False
    # by themselves they go, but not while it is paused
    g.mouse.click(200, 90); g.wait_for_timeout(3300); assert face(g) is False
    g.mouse.click(200, 90); but(g, 'تشغيل أو إيقاف').click(); g.wait_for_timeout(200); assert ev('v.paused'); g.wait_for_timeout(3300); assert face(g) is True; but(g, 'تشغيل أو إيقاف').click(); g.wait_for_timeout(200); assert not ev('v.paused')
    but(g, 'التالي').click(); assert ev('window.nexted') == 1
    # what people change while watching
    for name, what in [('بدون موسيقى', 'voice'), ('الجودة', 'quality'), ('إعدادات الفيديو', 'more'), ('تصغير الفيديو', 'small')]:
        g.mouse.click(200, 250) if not face(g) else None; but(g, name).click(); assert ev('__deck')[-1] == what, (name, ev('__deck'))
    but(g, 'تكرار').click(); assert ev('__again')[-1][0] == 'all' and but(g, 'تكرار').get_attribute('aria-pressed') == 'true'; shot(g, 'deck_on'); but(g, 'تكرار').click(); assert ev('__again')[-1][0] == 'off'
    ev("__deraCmd('speed',1.5)"); assert ev('v.playbackRate') == 1.5 and ev('R') == 1.5; ev("__deraCmd('speed',1)")
    # subtitles: none, then Arabic made from what is spoken, then off again
    g.mouse.click(200, 90) if not face(g) else None; but(g, 'الترجمة').click(); assert ev('window.set') is None
    ev("CC=[{languageCode:'en',kind:'asr'}]"); but(g, 'الترجمة').click(); g.wait_for_timeout(1000); assert ev('T.languageCode+T.translationLanguage.languageCode') == 'enar'; g.mouse.click(200, 90) if not face(g) else None; assert but(g, 'الترجمة').get_attribute('aria-pressed') == 'true'; but(g, 'الترجمة').click(); assert ev('T.languageCode') is None
    # a place in the video
    g.mouse.click(200, 90) if not face(g) else None
    r = ev(f"(()=>{{var r={IN}.shadowRoot.querySelector('.bar').getBoundingClientRect();return [r.left,r.top+r.height/2,r.width]}})()"); ev('v.pause()'); g.mouse.move(r[0] + 5, r[1]); g.mouse.down(); g.mouse.move(r[0] + r[2] / 2, r[1], steps=3); assert ev('v.currentTime') != 4; g.mouse.up(); g.wait_for_timeout(200); assert abs(ev('v.currentTime') - ev('v.duration') / 2) < .3, ev('v.currentTime')
    # twice at a side is ten seconds, thrice twenty; a single tap doesn't move it. The video lasts 8 s here, so what is asked is watched
    g.wait_for_timeout(400); ev("v.currentTime=1;v.play()"); g.wait_for_timeout(3400); assert face(g) is False; at = ev('v.currentTime'); g.mouse.click(350, 150); g.mouse.click(352, 150); g.wait_for_timeout(100); assert ev('v.currentTime') > 6.5 or ev('v.currentTime') < 1, ev('v.currentTime')
    tap = lambda s: ev(f"{IN}.shadowRoot.querySelector('.tap.{s}').textContent"); assert tap('r') == '+10 ث' and face(g) is False; g.mouse.click(352, 150); assert tap('r') == '+20 ث'; shot(g, 'deck_ahead'); g.wait_for_timeout(800)
    ev('v.currentTime=5'); g.mouse.click(40, 150); g.mouse.click(42, 150); g.wait_for_timeout(100); assert ev('v.currentTime') < 1.5 and tap('l') == '−10 ث', (ev('v.currentTime'), tap('l'))
    # it goes with the page
    ev('scrollTo(0,300)'); g.wait_for_timeout(700); assert ev(f"Math.abs({IN}.getBoundingClientRect().top-movie_player.getBoundingClientRect().top)") < 1; ev('scrollTo(0,0)'); g.wait_for_timeout(600)
    # full screen and back
    g.mouse.click(200, 150) if not face(g) else None; but(g, 'ملء الشاشة').click(); g.wait_for_timeout(900); assert ev('window.asked') == 1 and ev('!!document.fullscreenElement') and there(g)
    assert ev(f"(()=>{{var r={IN}.getBoundingClientRect();return r.width===innerWidth&&r.height===innerHeight}})()"); g.mouse.click(200, 300) if not face(g) else None; assert 'جبال السودة' in ev(f"{IN}.shadowRoot.querySelector('.name').textContent"); shot(g, 'deck_full'); but(g, 'تصغير الفيديو').click(); g.wait_for_timeout(700); assert not ev('!!document.fullscreenElement') and ev('__deck')[-1] == 'small' and len([x for x in ev('__deck') if x == 'small']) == 1; g.wait_for_timeout(500)
    assert ev(f"Math.abs({IN}.getBoundingClientRect().height-225)") < 1
    # YouTube's own come back for what is theirs: an advertisement, the end, another page, the car, the switch
    back = lambda: ev("getComputedStyle(theirs).visibility") == 'visible' and not there(g)
    ev("movie_player.classList.add('ad-showing')"); g.wait_for_timeout(650); assert back(); ev("movie_player.classList.remove('ad-showing')"); g.wait_for_timeout(650); assert there(g)
    ev('S=0'); g.wait_for_timeout(650); assert back() and ev('__decked')[-1] is False; ev('S=1'); g.wait_for_timeout(650); assert there(g)
    ev("movie_player.style.display='none'"); g.wait_for_timeout(650); assert back(), 'a video that YouTube says it cannot play'; ev("movie_player.style.display=''"); g.wait_for_timeout(650); assert there(g)
    ev("history.pushState({},'','/')"); g.wait_for_timeout(650); assert back(); ev("history.pushState({},'','/watch?v=aaaaaaaaaa1')"); g.wait_for_timeout(650); assert there(g)
    ev("__deraCmd('car',true)"); g.wait_for_timeout(100); assert not there(g); ev("__deraCmd('car',false)"); g.wait_for_timeout(650); assert there(g)
    ev("__deraCmd('deck',false)"); assert back(); ev("__deraCmd('deck',true)"); assert there(g)
    # switched off, or not a video's page: nothing of it
    g = page({'deck': False}); assert g.evaluate(IN + '===null') and g.evaluate("getComputedStyle(theirs).visibility") == 'visible'
    g = page(path='/shorts/x'); assert g.evaluate(IN + '===null')
    # on its side, full screen
    g = page(w=880, h=400); g.evaluate("document.getElementById('player-container-id').requestFullscreen()"); g.wait_for_timeout(900); g.mouse.click(440, 330) if not face(g) else None; shot(g, 'deck_side')
    print('errors', errs); assert not errs; b.close(); print('deck ok')
