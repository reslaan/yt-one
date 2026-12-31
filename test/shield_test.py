import os, json
from playwright.sync_api import sync_playwright
# Android's WebView gives the size of the page itself as the size of the window
MOCK = """
['Width','Height'].forEach(function(k){Object.defineProperty(window,'outer'+k,{configurable:true,get:function(){return window['inner'+k]}})});
window._dera={conf:function(h,t){return JSON.stringify(Object.assign({on:!/off/.test(h),css:'.site-ad{display:none!important}\\nbad:::x{display:none}\\n#second{display:none!important}',fill:'cover',keyboard:true,seed:'s',tube:!!window.__tube},window.__conf||{}))},segments:function(id){(window.__ids=window.__ids||[]).push(id)},slept:function(){window.__slept=(window.__slept||0)+1},player:function(t,b){window.__player=[t,b]},watch:function(u,t,c){(window.__watch=window.__watch||[]).push(u);window.__watched=[t,c]},leave:function(u){(window.__leave=window.__leave||[]).push(u)},touched:function(t){window.__top=t},bar:function(b){(window.__bars=window.__bars||[]).push(b)},tint:function(c){(window.__tints=window.__tints||[]).push(c)},
names:function(h,n){(window.__asked=window.__asked||[]).push(n);return n.split('\\n').indexOf('.late-ad')>=0?'.late-ad{display:none!important}':''},
media:function(p,t,a,r,w,h,d,c,x,i){(window.__media=window.__media||[]).push([p,t,a,r,w,h,d,c,x,i])},levels:function(j){(window.__levels=window.__levels||[]).push(j)},frontNone:function(n){(window.__none=window.__none||[]).push(n)},front:function(n,j){(window.__front=window.__front||[]).push(j);(window.__fname=window.__fname||[]).push(n)},feed:function(j){(window.__feed=window.__feed||[]).push(JSON.parse(j))},chips:function(j){(window.__chips=window.__chips||[]).push(JSON.parse(j))},share:function(u,t){(window.__shared=window.__shared||[]).push([u,t])},picked:function(i){(window.__picked=window.__picked||[]).push(i)},related:function(j){(window.__related=window.__related||[]).push(JSON.parse(j))},over:function(){window.__over=(window.__over||0)+1},again:function(m,f,t){(window.__again=window.__again||[]).push([m,f,t])},soundTaken:function(o){(window.__asks=window.__asks||[]).push(o);return !!window.__taken},note:function(t){(window.__notes=window.__notes||[]).push(t)},decked:function(o){(window.__decked=window.__decked||[]).push(o)},deck:function(w){(window.__deck=window.__deck||[]).push(w)},field:function(t){(window.__field=window.__field||[]).push(t)}};
"""
SRC = open('assets/shield.js').read().replace('/*voice.js*/', open('assets/voice.js').read()).replace('/*deck.js*/', open('assets/deck.js').read())
VIDEO = open('build/v.webm','rb').read()
PAGE = """<!doctype html><title>T</title><body style="margin:0"><script>window.early=[typeof window._dera, typeof window.__deraCmd];
var ytInitialPlayerResponse={videoDetails:{title:'x'},adPlacements:[1],playerAds:[2],adSlots:[3]};</script>
<div class=site-ad>ad</div><div id=second>ad</div><p>ok</p><form id=f action=/go><input id=q name=q><textarea id=ta></textarea><input type=checkbox id=cb></form>
<div id=movie_player style="width:300px"><div style="position:relative"><video id=v src=/v.webm style="position:absolute;width:300px;height:169px;left:10px"></video></div></div><button id=fs style="position:absolute;top:300px">fs</button>
<canvas id=c width=40 height=40></canvas><script>fs.onclick=function(){movie_player.requestFullscreen()};f.onsubmit=function(e){e.preventDefault();window.sent=q.value}</script>"""
with sync_playwright() as p:
    b = p.chromium.launch(executable_path=os.environ.get('CHROME','/usr/bin/google-chrome'), args=['--no-sandbox','--autoplay-policy=no-user-gesture-required'])
    def page(host, body=PAGE, path='/', tube=False, conf=None):
        c = b.new_context(viewport={'width':800,'height':480}); g = c.new_page(); g.errs=[]
        g.on('pageerror', lambda e: g.errs.append(str(e)))
        def h(r):
            u = r.request.url
            if 'v.webm' in u: r.fulfill(body=VIDEO, content_type='video/webm')
            elif 'player.json' in u: r.fulfill(json={'playabilityStatus':1,'adPlacements':[1],'adSlots':[2]})
            elif 'frame' in u: r.fulfill(body='<!doctype html><video id=v src=/v.webm></video>', content_type='text/html')
            else: r.fulfill(body=body, content_type='text/html')
        c.route('**/*', h); g.add_init_script(('window.__tube=1;' if tube else '') + 'window.__conf=' + json.dumps(conf or {}) + ';' + MOCK + SRC); g.goto(f'https://{host}{path}'); return g
    g = page('m.youtube.com'); ev = g.evaluate
    assert ev('early') == ['undefined','function'], ev('early')
    assert ev("getComputedStyle(document.querySelector('.site-ad')).display+getComputedStyle(second).display") == 'nonenone'
    assert ev('JSON.stringify(ytInitialPlayerResponse)') == '{"videoDetails":{"title":"x"}}'
    assert ev("JSON.stringify(JSON.parse('{\"a\":1,\"playerResponse\":{\"adPlacements\":[1],\"z\":2},\"adSlots\":1}'))") == '{"a":1,"playerResponse":{"z":2}}'
    assert ev("fetch('/player.json').then(r=>r.json()).then(j=>JSON.stringify(j))") == '{"playabilityStatus":1}'
    assert ev("JSON.parse('null')") is None and ev("JSON.parse('[1,2]').length") == 2
    assert 'native code' in ev('JSON.parse.toString()')
    assert ev('document.hidden') is False
    # sound
    ev("navigator.mediaSession.metadata=new MediaMetadata({title:'سورة',artist:'قارئ',artwork:[{src:'https://i.ytimg.com/a.jpg'}]})")
    ev('v.play()'); g.wait_for_timeout(500)
    m = ev('__media'); assert m[-1][:3] == [True,'سورة','قارئ'] and m[-1][3].startswith('https://i.ytimg'), m
    ev("__deraCmd('pause')"); g.wait_for_timeout(400); assert ev('__media')[-1][0] is False and ev('v.paused')
    ev("__deraCmd('play')"); g.wait_for_timeout(400); assert ev('__media')[-1][0] is True
    ev("movie_player.nextVideo=function(){window.nexted=1}"); ev("__deraCmd('next')"); assert ev('window.nexted') == 1
    # full screen
    g.click('#fs'); g.wait_for_timeout(800)
    box = ev("(()=>{var r=v.getBoundingClientRect();return [Math.round(r.left),Math.round(r.top),Math.round(r.width),Math.round(r.height),getComputedStyle(v).objectFit,innerWidth,innerHeight]})()")
    print('fullscreen', box); assert box[0]==0 and box[1]==0 and box[2]==box[5] and box[3]==box[6] and box[4]=='cover'
    ev("v.style.width='100px'"); assert ev('v.getBoundingClientRect().width') == box[5]
    ev("__deraCmd('fill','contain')"); assert ev('getComputedStyle(v).objectFit') == 'contain'
    ev('document.exitFullscreen()'); g.wait_for_timeout(800); assert ev("v.hasAttribute('data-dera-fit')") is False
    # typing
    g.focus('#q'); assert ev('__field')[-1] == 'text'
    for c in 'بحث': ev("c=>__deraCmd('type',c)", c)
    ev("__deraCmd('erase')"); ev("__deraCmd('type','!')"); assert ev('q.value') == 'بح!'
    ev("__deraCmd('enter')"); assert ev('window.sent') == 'بح!'
    ev("ta.focus()"); ev("__deraCmd('type','a')"); ev("__deraCmd('enter')"); ev("__deraCmd('type','b')"); assert ev('ta.value') == 'a\nb', repr(ev('ta.value'))
    ev("cb.focus()"); g.wait_for_timeout(250); assert ev('__field')[-1] == ''
    ev("q.focus()"); ev("__deraCmd('done')"); g.wait_for_timeout(250); assert ev('__field')[-1] == ''
    assert not g.errs, g.errs
    # an ordinary site: names looked up as they appear
    g = page('news.com'); ev = g.evaluate; g.wait_for_timeout(200)
    ev("document.body.insertAdjacentHTML('beforeend','<div><b class=\"x late-ad\" id=late>ad</b></div>')"); g.wait_for_timeout(300)
    assert ev('getComputedStyle(late).display') == 'none'
    n = len(ev('__asked')); ev("document.body.insertAdjacentHTML('beforeend','<i class=x></i>')"); g.wait_for_timeout(300); assert len(ev('__asked')) == n
    ev('document.adoptedStyleSheets=[]'); ev("document.body.insertAdjacentHTML('beforeend','<i class=yy></i>')"); g.wait_for_timeout(300); assert ev('getComputedStyle(late).display') == 'none'
    assert ev('navigator.globalPrivacyControl') is True and ev("'ytInitialPlayerResponse' in window && ytInitialPlayerResponse.adSlots.length") == 1
    assert ev("(()=>{var g=c.getContext('2d');g.fillRect(0,0,20,20);var a=c.toDataURL(),b=c.toDataURL();return a===b&&a.length>50&&g.getImageData(0,0,40,40).data.length})()") == 6400
    assert not g.errs, g.errs
    # shields off for a site: page untouched, but sound and typing still work
    g = page('off.com'); ev = g.evaluate; assert ev("getComputedStyle(second).display") == 'block' and ev('typeof __deraCmd') == 'function' and ev('navigator.globalPrivacyControl') in (None, False)
    # a video in another site's frame
    g = page('embed.com', '<iframe src="https://frame.com/frame" allow="autoplay"></iframe>'); g.wait_for_timeout(300)
    f = [x for x in g.frames if 'frame.com' in x.url][0]; f.evaluate('v.play()'); g.wait_for_timeout(400); assert f.evaluate('__media')[-1][0] is True
    g.evaluate("__deraCmd('pause')"); g.wait_for_timeout(300); assert f.evaluate('v.paused')
    # sound in the background: YouTube's own pause is undone, the user's isn't
    g = page('m.youtube.com'); ev = g.evaluate
    def go(): ev('v.play()'); g.wait_for_timeout(400)
    go(); ev("__deraCmd('away',true)"); g.wait_for_timeout(100); ev('v.pause()'); g.wait_for_timeout(1500); assert not ev('v.paused'), 'pause while away'
    ev("__deraCmd('pause')"); g.wait_for_timeout(1500); assert ev('v.paused'), 'our pause button'
    ev("__deraCmd('play')"); g.wait_for_timeout(300); assert not ev('v.paused'), 'our play button while away'
    ev("__deraCmd('away',false)"); go()
    ev('v.pause()'); g.wait_for_timeout(300); ev("__deraCmd('away',true)"); g.wait_for_timeout(1200); assert not ev('v.paused'), 'paused just before we heard'
    ev("__deraCmd('away',false)"); go(); g.mouse.click(600,400); ev('v.pause()'); g.wait_for_timeout(200); ev("__deraCmd('away',true)"); g.wait_for_timeout(1500); assert ev('v.paused'), 'finger pause then leaving'
    ev("__deraCmd('away',false)"); go(); ev("window.__taken=1;__deraCmd('away',true)"); ev('v.pause()'); g.wait_for_timeout(1500); assert ev('v.paused'), 'phone call'
    ev("window.__taken=0;__deraCmd('away',false)"); go(); ev("v.addEventListener('playing',()=>setTimeout(()=>v.pause(),30));__deraCmd('away',true)"); ev('v.pause()'); g.wait_for_timeout(7000); assert ev('v.paused'), 'gives up'
    assert not g.errs, g.errs
    # YouTube as an app: its own bar goes, ours presses it, and what doesn't answer is loaded
    BAR = '<body style="background:#0f0f0f"><ytm-app><ytm-pivot-bar-renderer>' + ''.join(f'<ytm-pivot-bar-item-renderer><div class="pivot-bar-item-tab {c}" role=tab onclick="{a}">x</div></ytm-pivot-bar-item-renderer>' for c, a in [('pivot-w2w', "history.pushState(0,'','/')"), ('pivot-shorts', "window.dead=1"), ('pivot-subs', "history.pushState(0,'','/feed/subscriptions')")]) + '</ytm-pivot-bar-renderer><div id=player-control-container><button class=fullscreen-icon onclick="movie_player.requestFullscreen()">f</button></div></ytm-app>' + PAGE.split('</script>', 1)[1]
    g = page('m.youtube.com', BAR); ev = g.evaluate; shown = "getComputedStyle(document.querySelector('ytm-pivot-bar-renderer')).display"
    assert ev(shown) != 'none'; ev("__deraCmd('tube',true)"); assert ev(shown) == 'none'; ev("__deraCmd('tube',false)"); assert ev(shown) != 'none'
    g = page('m.youtube.com', BAR, tube=True); ev = g.evaluate; assert ev(shown) == 'none' and ev('__tints') == ['#0f0f0f'], ev('__tints')
    ev('window.same=1'); assert ev("__deraCmd('go','/feed/subscriptions')") is True; g.wait_for_timeout(1800); assert ev('location.pathname') == '/feed/subscriptions' and ev('window.same') == 1
    ev("__deraCmd('go','/shorts')"); assert ev('window.dead') == 1; g.wait_for_timeout(2300); assert ev('location.pathname') == '/shorts' and ev('window.same') is None and ev('__tints')[-1] == '#000000'
    ev("__deraCmd('go','/feed/library')"); g.wait_for_timeout(700); assert ev('location.pathname') == '/feed/library'; assert ev("__deraCmd('go','/nothing')") is False
    # during a video the bar comes with a swipe, stays while reading, and rests again back at the video
    TOP = '<ytm-mobile-topbar-renderer><div id=tools><button id=lens aria-label=Search></button><button id=more></button><div id=pill><i></i><div><span>Open App</span></div></div></div></ytm-mobile-topbar-renderer>'
    g = page('m.youtube.com', BAR.replace('<ytm-app>', '<ytm-app>' + TOP) + '<div style="height:3000px"></div>', '/watch?v=1', True); ev = g.evaluate; g.wait_for_timeout(1200)
    assert ev("[pill,tools,lens].map(e=>getComputedStyle(e).display)") == ['none','block','inline-block'], ev("[pill,tools,lens].map(e=>getComputedStyle(e).display)")
    ev("pill.querySelector('span').textContent='Me'"); g.wait_for_timeout(1100); assert ev('getComputedStyle(pill).display') == 'block'
    swipe = lambda a, b: ev("([a,b])=>{var t=(n,y)=>document.body.dispatchEvent(new TouchEvent(n,{bubbles:true,touches:[new Touch({identifier:1,target:document.body,clientX:50,clientY:y})]}));t('touchstart',a);t('touchmove',b)}", [a, b])
    ev('v.loop=true;v.play()'); swipe(300, 310); assert ev('window.__bars') is None; swipe(300, 200); assert ev('__bars') == [True]; ev('scrollTo(0,600)'); g.wait_for_timeout(5500); assert ev('__bars') == [True]
    ev('scrollTo(0,0)'); swipe(200, 300); g.wait_for_timeout(2000); assert ev('__bars') == [True]; g.wait_for_timeout(3500); assert ev('__bars') == [True, False]; swipe(200, 300); assert ev('__bars') == [True, False, True]
    # the video made small: where it is, what a link does meanwhile, and a video that comes in silent
    LINKS = '<a id=vid href="/watch?v=9"><i id=pic>p</i><button id=dots>:</button></a><a id=other href="/feed/history">h</a><script>window.spa=0;addEventListener("click",function(e){spa++;e.preventDefault()})</script>'
    g = page('m.youtube.com', BAR + LINKS, '/watch?v=1', True); ev = g.evaluate; g.wait_for_timeout(1200); r = ev('(()=>{var r=v.getBoundingClientRect();return [r.top/innerWidth,r.bottom/innerWidth]})()')
    assert all(abs(a - b) < .002 for a, b in zip(ev('__player'), r)) and r[1] > r[0] + .1, (ev('__player'), r)
    ev('pic.click()'); assert ev('spa') == 1 and ev('window.__watch') is None
    ev("__deraCmd('mini',true)"); ev('pic.click()'); assert ev('spa') == 1 and ev('__watch') == ['https://m.youtube.com/watch?v=9']; ev('dots.click();other.click()'); assert ev('spa') == 2 and ev('__watch.length') == 1 and ev('__leave') == ['https://m.youtube.com/feed/history'], ev('[spa,__leave]')
    ev("__deraCmd('mini',false)"); ev('pic.click()'); assert ev('spa') == 3
    # a video that has ended can still be pulled down: YouTube hides it or moves it away, and another one may play in the list
    ENDED = BAR.replace('width:300px"><div', 'width:100%;height:169px"><div', 1) + '<video id=other src=/v.webm muted style="display:block;margin-top:300px;width:300px;height:169px"></video><div style="height:3000px"></div>'
    for gone in ["v.style.top='-400px'", "v.style.display='none'", "v.parentElement.style.display='none'"]:
        for tall in [True, False]:
            g = page('m.youtube.com', ENDED if tall else ENDED.replace('height:169px', 'height:0', 1), '/watch?v=aaaaaaaaaaa', True); g.set_viewport_size({'width':400,'height':800}); ev = g.evaluate
            down = "document.body.dispatchEvent(new TouchEvent('touchstart',{bubbles:true,touches:[new Touch({identifier:1,target:document.body,clientX:50,clientY:80})]}))"
            ev("fetch('/v.webm').then(r=>r.blob()).then(b=>{v.src=URL.createObjectURL(b);v.loop=false;return v.play()})"); g.wait_for_timeout(300); ev(down); was = ev('__player'); same = lambda a: abs(a[0] - was[0]) < .03 and abs(a[1] - was[1]) < .03; ev('v.currentTime=v.duration'); g.wait_for_function('v.ended'); ev(gone); ev(down)
            at = ev('__player'); assert same(at), (gone, tall, at)
            # made small it stays over, and is not begun again
            ev("__deraCmd('away',true);__deraCmd('alone',true)"); g.wait_for_timeout(700); at = ev('__player'); assert ev('v.ended && v.paused') and same(at), (gone, tall, at)
            ev("__deraCmd('alone',false);__deraCmd('away',false);scrollTo(0,900)"); ev(down); at = ev('__player'); assert at[1] <= 0, (gone, tall, at)
            ev("scrollTo(0,0);__deraCmd('play')"); assert not g.errs, g.errs
    # a list stays where it is: its videos open on another page, with what is known of them
    LIST = '''<!doctype html><meta charset=utf-8><body><script>window.spa=0;addEventListener("click",function(e){spa++;e.preventDefault()})</script>
<ytm-video-with-context-renderer id=c1><a href="/watch?v=aaaaaaaaaa1&pp=1"><i id=p1>p</i></a><h3>عنوان   أول</h3><a id=ch href="/@ch">ق</a><ytm-badge-and-byline-renderer id=by>قناة • 5</ytm-badge-and-byline-renderer><ytm-menu id=m1><button>:</button></ytm-menu></ytm-video-with-context-renderer>
<ytm-shorts-lockup-view-model id=c2><a id=s1 href="/shorts/aaaaaaaaaa2">s</a><b id=s2>x</b></ytm-shorts-lockup-view-model><a id=out href="https://a.com/watch?v=1">o</a><a id=sub href="/feed/subscriptions">s</a>
<div id=bar style="position:fixed;top:0;height:20px">b</div><div id=box style="height:50px;overflow:auto"><p id=in style="height:200px">x</p></div><div style="height:3000px"></div>'''
    g = page('m.youtube.com', LIST, '/', True); ev = g.evaluate
    ev('p1.click()'); assert ev('spa') == 0 and ev('__watch') == ['https://m.youtube.com/watch?v=aaaaaaaaaa1&pp=1'] and ev('__watched') == ['عنوان أول', 'قناة'], ev('__watched')
    ev('by.click()'); assert ev('spa') == 0 and ev('__watch[1]') == 'https://m.youtube.com/watch?v=aaaaaaaaaa1'
    for i, x in enumerate(['ch', 'm1.firstChild', 's1', 's2', 'out', 'sub']): ev(x.replace('m1.firstChild', 'm1.firstElementChild') + '.click()'); assert ev('spa') == i + 1 and ev('__watch.length') == 2, x
    assert ev('window.__leave') is None
    touch = lambda x: ev("x=>{var n=document.getElementById(x);n.dispatchEvent(new TouchEvent('touchstart',{bubbles:true,touches:[new Touch({identifier:1,target:n,clientX:9,clientY:9})]}));return __top}", x)
    assert touch('c1') and touch('in') and not touch('bar'); ev('box.scrollTop=20'); assert not touch('in'); ev('scrollTo(0,100)'); assert not touch('c1')
    g = page('m.youtube.com', LIST, '/', False); g.evaluate('p1.click()'); assert g.evaluate('spa') == 1 and g.evaluate('window.__watch') is None
    g = page('m.youtube.com', BAR, '/watch?v=1', True); ev = g.evaluate; ev("v.loop=true;v.muted=true;movie_player.unMute=function(){window.un=1};v.play()"); g.wait_for_timeout(500); assert ev('window.un') == 1 and not ev('v.muted')
    ev("v.muted=true;v.pause();v.play()"); g.wait_for_timeout(400); assert ev('v.muted')
    g = page('m.youtube.com', BAR, '/', True); ev = g.evaluate; ev("v.muted=true;v.play()"); g.wait_for_timeout(1300); assert ev('v.muted') and ev('window.__player') == [0, 0], ev('window.__player')
    # the bar takes its room from the bottom: what is read stays, and what the page keeps down there moves up
    g = page('m.youtube.com', BAR + '<div style="height:3000px"><p id=read style="margin-top:900px">x</p></div><div id=list style="position:fixed;bottom:0;left:0;right:0;height:50px">list</div>', '/watch?v=1', True); ev = g.evaluate
    g.set_viewport_size({'width':412,'height':780}); ev('scrollTo(0,700)'); g.wait_for_timeout(200); at = ev('[scrollY,read.getBoundingClientRect().top]'); g.set_viewport_size({'width':412,'height':720}); g.wait_for_timeout(200)
    assert ev('[scrollY,read.getBoundingClientRect().top]') == at and ev('list.getBoundingClientRect().bottom') == 720
    # quality: the best allowed that the video has, once for each video; back to YouTube's choice when nothing is set
    API = "window.sets=[];window.vid='a';movie_player.getVideoData=function(){return {video_id:vid}};movie_player.getAvailableQualityLevels=function(){return ['hd1080','large','medium','tiny','auto']};movie_player.setPlaybackQualityRange=function(a,b){sets.push(a+b)};v.loop=true;"
    API += "window.got='';movie_player.getPlaybackQuality=function(){return window.stuck||(sets.length?sets[sets.length-1].replace(/^(.+)\\1$/,'$1'):'medium')};"
    g = page('m.youtube.com', BAR, '/watch?v=1', True); ev = g.evaluate; ev(API + 'v.play()'); g.wait_for_timeout(300); assert ev('sets') == []
    ev("__deraCmd('quality','hd720')"); assert ev('sets') == ['largelarge'], ev('sets'); ev("v.pause();v.play()"); g.wait_for_timeout(300); assert ev('sets.length') == 1
    # "auto" is the best the video has
    ev("__deraCmd('quality','auto')"); assert ev('sets')[-1] == 'hd1080hd1080'; n = ev('sets.length'); ev("vid='b';v.pause();v.play()"); g.wait_for_timeout(300); assert ev('sets.length') == n + 1 and ev('sets')[-1] == 'hd1080hd1080'
    ev("__deraCmd('quality','tiny')"); assert ev('sets')[-1] == 'tinytiny'; ev("__deraCmd('quality','auto')"); assert ev('sets')[-1] == 'hd1080hd1080'
    # passed over by a player that wasn't ready, it is asked again
    n = ev('sets.length'); ev("stuck='tiny';vid='c';v.pause();v.play()"); g.wait_for_timeout(3200); assert ev('sets.length') == n + 2; ev("stuck=''"); assert json.loads(ev('__levels')[-1])['have'] == ['hd1080','large','medium','tiny']
    # one that stands still gets less, and what was chosen by hand stays
    ev("__deraCmd('quality','hd1080')"); STALL = "(async()=>{for(var i=0;i<2;i++){v.dispatchEvent(new Event('waiting'));await new Promise(r=>setTimeout(r,900));v.dispatchEvent(new Event('playing'))}})()"
    ev('v.pause()'); g.wait_for_timeout(6600); n = ev('sets.length'); ev(STALL); assert ev('sets.length') == n; ev("__deraCmd('quality','auto')"); ev(STALL); assert ev('sets')[-1] == 'largelarge', ev('sets')
    # in the car as well, up to 1080
    g = page('m.youtube.com', BAR, '/watch?v=1', True, {'quality':'auto','car':True}); ev = g.evaluate; ev(API + "movie_player.getAvailableQualityLevels=function(){return ['hd2160','hd1440','hd1080','large','auto']};v.play()"); g.wait_for_timeout(300); assert ev('sets')[-1] == 'hd1080hd1080'; ev("__deraCmd('car',false)"); assert ev('sets')[-1] == 'hd1440hd1440'
    # in a list, where it isn't to play: the least, and what was chosen once it is opened
    g = page('m.youtube.com', BAR, '/', True, {'noPreviews':True,'quality':'hd1080'}); ev = g.evaluate; ev(API + "v.muted=true"); g.evaluate("v.dispatchEvent(new Event('loadedmetadata'))"); assert ev('sets') == ['tinytiny'], ev('sets'); ev("history.pushState(0,'','/watch?v=a');v.dispatchEvent(new Event('playing'))"); assert ev('sets')[-1] == 'hd1080hd1080', ev('sets')
    assert ev("getComputedStyle(v).webkitTapHighlightColor") == 'rgba(0, 0, 0, 0)'; ev("__deraCmd('tube',false)"); assert ev("getComputedStyle(v).webkitTapHighlightColor") != 'rgba(0, 0, 0, 0)'
    g = page('m.youtube.com', BAR, '/watch?v=1', True); ev = g.evaluate; ev(API + "vid='c';v.play()"); g.wait_for_timeout(300)
    # held: twice the speed, and what the finger does afterwards is not a tap; a finger that moves, or is on a button, is something else
    ev("window.ends=0;document.addEventListener('touchend',()=>ends++);window.T=(n,x,y,el)=>(el||v).dispatchEvent(new TouchEvent(n,{bubbles:true,cancelable:true,touches:n==='touchend'?[]:[new Touch({identifier:1,target:v,clientX:x,clientY:y})]}));window.at=v.getBoundingClientRect();v.playbackRate=1.25")
    ev("T('touchstart',at.left+50,at.top+50)"); g.wait_for_timeout(650); assert ev('v.playbackRate') == 2 and ev("[...document.querySelectorAll('div')].some(d=>d.textContent==='2x')"); ev("T('touchend')"); assert ev('v.playbackRate') == 1.25 and ev('ends') == 0 and not ev("[...document.querySelectorAll('div')].some(d=>d.textContent==='2x')")
    ev("T('touchstart',at.left+50,at.top+50);T('touchmove',at.left+80,at.top+50)"); g.wait_for_timeout(650); assert ev('v.playbackRate') == 1.25; ev("T('touchend')"); assert ev('ends') == 1
    ev("T('touchstart',at.left+50,at.top+50,document.querySelector('.fullscreen-icon'))"); g.wait_for_timeout(650); assert ev('v.playbackRate') == 1.25; ev("T('touchstart',at.left+50,at.bottom+40)"); g.wait_for_timeout(650); assert ev('v.playbackRate') == 1.25; ev("T('touchend')")
    # the line in the notification: how long, where, how fast; and moved from there, by the player when there is one
    ev("fetch('/v.webm').then(r=>r.blob()).then(b=>{v.src=URL.createObjectURL(b)})"); g.wait_for_timeout(500); ev("vid='none';v.playbackRate=1;v.play()"); g.wait_for_timeout(700); m = ev('__media')[-1]; assert abs(m[6] - 8) < .1 and 0 <= m[7] < 1.5 and m[8] == 1, m
    ev("__deraCmd('seek',5)"); g.wait_for_timeout(500); m = ev('__media')[-1]; assert 4.9 < m[7] < 6, m; ev("v.playbackRate=1.5"); g.wait_for_timeout(300); assert ev('__media')[-1][8] == 1.5; ev("movie_player.seekTo=function(t,b){window.sought=[t,b]};__deraCmd('seek',2.5)"); assert ev('sought') == [2.5, True]; ev('movie_player.seekTo=null;v.playbackRate=1')
    # sponsors: only this video's, only to skip, once
    ev("v.loop=true;v.playbackRate=1;vid='abcdefghijk';__deraCmd('sponsor',true)"); assert ev('__ids') == ['abcdefghijk']
    # a video that can be moved in
    ev("fetch('/v.webm').then(r=>r.blob()).then(b=>{v.src=URL.createObjectURL(b)})"); g.wait_for_timeout(500); ev('v.pause();v.currentTime=.2'); g.wait_for_timeout(300)
    ev('''j=>__deraCmd('segments',j)''', json.dumps([{'videoID':'zzzzzzzzzzz','segments':[{'segment':[0,7],'category':'sponsor','actionType':'skip'}]}, {'videoID':'abcdefghijk','segments':[{'segment':[1,4],'category':'sponsor','actionType':'skip'},{'segment':[5,6.5],'category':'sponsor','actionType':'mute'}]}]))
    ev('v.currentTime=.6;v.play()'); g.wait_for_function('v.currentTime>=1.4', timeout=5000); t = ev('v.currentTime'); assert 4 <= t < 5, t; assert ev("[...document.querySelectorAll('div')].some(d=>/Skipped/.test(d.textContent)&&!d.children.length)"); ev('v.currentTime=2'); g.wait_for_timeout(600); assert 2 < ev('v.currentTime') < 3.5
    ev("vid='lmnopqrstuv';v.pause();v.play()"); g.wait_for_timeout(300); assert ev('__ids.length') == 2; ev("__deraCmd('segments','broken')"); ev("__deraCmd('sponsor',false)"); ev("vid='q';v.pause();v.play()"); g.wait_for_timeout(200); assert ev('__ids.length') == 2
    # Shorts, only in YouTube's app and only when asked
    ev("document.body.insertAdjacentHTML('beforeend','<ytm-rich-section-renderer id=sec><ytm-shorts-lockup-view-model>s</ytm-shorts-lockup-view-model></ytm-rich-section-renderer><ytm-video-with-context-renderer id=sv><a href=/shorts/1>s</a></ytm-video-with-context-renderer><ytm-video-with-context-renderer id=nv><a href=/watch?v=1>v</a></ytm-video-with-context-renderer>')")
    dis = "[sec,sv,nv].map(e=>getComputedStyle(e).display=='none')"; assert ev(dis) == [False]*3; ev("__deraCmd('noShorts',true)"); assert ev(dis) == [True, True, False]; ev("__deraCmd('tube',false)"); assert ev(dis) == [False]*3; ev("__deraCmd('tube',true);__deraCmd('noShorts',false)")
    # asleep at the end of the video: stopped before the next begins, and the next one too if it comes; a touch wakes it
    ev("touched=0;v.playbackRate=1;v.loop=false;v.currentTime=0;__deraCmd('away',true);__deraCmd('sleep',true);v.play()"); g.wait_for_function('v.paused', timeout=20000); assert ev('window.__slept') == 1 and ev('v.duration-v.currentTime') < 1, ev('[v.duration,v.currentTime]')
    ev('v.currentTime=0;v.play()'); g.wait_for_timeout(1500); assert ev('v.paused'); ev("__deraCmd('play')"); g.wait_for_timeout(500); assert not ev('v.paused'); ev("__deraCmd('away',false);dispatchEvent(new PointerEvent('pointerdown'));v.play()"); g.wait_for_timeout(500); assert not ev('v.paused') and ev('window.__slept') == 1
    # back at the place it was left: once, only for that video, and not over one that is further already
    SEEK = "fetch('/v.webm').then(r=>r.blob()).then(b=>{v.src=URL.createObjectURL(b);v.loop=false;return v.play()})"
    g = page('m.youtube.com', BAR, '/watch?v=aaaaaaaaaaa', True, {'resume':{'id':'aaaaaaaaaaa','at':6}}); ev = g.evaluate; ev(SEEK); g.wait_for_timeout(500); assert 6 <= ev('v.currentTime') < 7.5, ev('v.currentTime'); m = ev('__media')[-1]; assert m[9] == 'aaaaaaaaaaa' and m[7] >= 6, m
    ev('v.currentTime=.5'); g.wait_for_timeout(500); assert ev('v.currentTime') < 2
    g = page('m.youtube.com', BAR, '/watch?v=bbbbbbbbbbb', True, {'resume':{'id':'aaaaaaaaaaa','at':6}}); ev = g.evaluate; ev(SEEK); g.wait_for_timeout(500); assert ev('v.currentTime') < 2
    # an advertisement isn't the video
    ev("movie_player.classList.add('ad-showing')"); ev("v.playbackRate=1.1"); g.wait_for_timeout(300); assert ev('__media')[-1][9] == ''; ev("movie_player.classList.remove('ad-showing')")
    # repeated: a part of it, the whole of it past its end, and no longer once another video is on
    ev("v.playbackRate=1;v.currentTime=1;v.play()"); g.wait_for_timeout(100); ev("__deraCmd('again','part')"); a = ev('__again')[-1]; assert a[0] == 'part' and .9 < a[1] < 1.3 and abs(a[2] - 8) < .1, a
    ev("v.currentTime=3"); g.wait_for_timeout(300); ev("__deraCmd('again','to')"); a = ev('__again')[-1]; assert 3 <= a[2] < 3.8, a; seen = [(g.wait_for_timeout(150), ev('v.currentTime'))[1] for _ in range(30)]; assert max(seen[2:]) < a[2] + .1 and min(seen) >= a[1] - .05 and sum(1 for x, y in zip(seen, seen[1:]) if y < x) >= 2, seen
    ev("__deraCmd('again','to+1');__deraCmd('again','from-1')"); b2 = ev('__again')[-1]; assert abs(b2[2] - a[2] - 1) < .01 and abs(b2[1] - (a[1] - 1)) < .01, (a, b2); ev("for(var i=0;i<20;i++)__deraCmd('again','to-1')"); a = ev('__again')[-1]; assert abs(a[2] - a[1] - 1) < .01
    ev("window.over=0;v.addEventListener('ended',()=>over++);__deraCmd('again','all');v.currentTime=7"); g.wait_for_timeout(2000); assert ev('v.currentTime') < 2 and not ev('v.paused') and ev('over') == 0, ev('[v.currentTime,v.paused,over]')
    ev("v.currentTime=v.duration"); g.wait_for_timeout(700); assert ev('v.currentTime') < 2 and not ev('v.paused') and ev('over') == 0, ev('[v.currentTime,v.paused,over]')
    ev("__deraCmd('sleep',true);v.currentTime=7"); g.wait_for_timeout(1500); assert ev('v.paused') and ev('window.__slept') == 1; ev("__deraCmd('play')"); g.wait_for_timeout(300)
    ev("history.pushState(0,'','/watch?v=ccccccccccc');v.currentTime=7;v.play()"); g.wait_for_timeout(1800); assert ev('__again')[-1][0] == 'off' and ev('over') == 1, (ev('__again')[-1], ev('over'))
    # subtitles: the maker's when something else is spoken; none for Arabic, and taken away again; YouTube's own only when wanted
    CC = "window.subs=[];window.tracks=[];movie_player.setOption=function(m,o,x){subs.push(x)};movie_player.loadModule=function(){};window.vid='a1';movie_player.getVideoData=function(){return {video_id:vid}};movie_player.getPlayerResponse=function(){return {videoDetails:{videoId:vid,title:window.name1||'Trip'},captions:{playerCaptionsTracklistRenderer:{captionTracks:tracks}}}};v.loop=true;window.nextVid=function(i,t){vid=i;tracks=t;v.pause();v.play()};"
    EN, AR, ARS = {'languageCode':'en','kind':'asr'}, {'languageCode':'ar'}, {'languageCode':'ar','kind':'asr'}
    g = page('m.youtube.com', BAR, '/watch?v=1', True, {'captions':'made'}); ev = g.evaluate; ev(CC); nxt = lambda i, *t: (ev('([i,t])=>nextVid(i,t)', [i, list(t)]), g.wait_for_timeout(2300))
    nxt('a1', EN, AR); assert ev('subs') == [{'languageCode':'ar'}]*2, ev('subs'); ev('v.pause();v.play()'); g.wait_for_timeout(2300); assert ev('subs.length') == 2
    nxt('a2', ARS, AR); assert ev('subs')[2:] == [{}]; nxt('a3', EN); assert ev('subs.length') == 3; ev("name1='رحلة'"); nxt('a4', AR); assert ev('subs.length') == 3; ev("name1=''")
    ev("__deraCmd('captions','any')"); nxt('a5', EN); s5 = ev('subs')[-1]; assert s5['languageCode'] == 'en' and s5['translationLanguage']['languageCode'] == 'ar'; ev("__deraCmd('captions','off')"); n = ev('subs.length'); nxt('a6', EN, AR); assert ev('subs.length') == n
    # lists: channels, words and what was seen. Before the first drawing, only where it is meant, and taken back
    card = lambda i, t, c, h, w=0: f'<ytm-rich-item-renderer id=r{i}><ytm-video-with-context-renderer id=k{i}><a href="/watch?v={str(i)*11}">p' + (f'<div class="thumbnail-overlay-resume-playback-progress" style="width:{w}%"></div>' if w else '') + f'</a><a href="{h}">c</a><h3>{t}</h3><ytm-badge-and-byline-renderer><span class="ytm-badge-and-byline-item-byline">{c}</span><span>•</span><span class="ytm-badge-and-byline-item-byline">5 views</span></ytm-badge-and-byline-renderer></ytm-video-with-context-renderer></ytm-rich-item-renderer>'
    LIST = card(1,'أهداف الكُرة اليوم','رياضة','/@Sport') + card(2,'فكرة جديدة','أفكار','/@ideas') + card(3,'طبخ','مطبخ أمي','/@Kitchen/videos') + card(4,'x','C4','/@c4',95) + card(5,'y','C5','/@c5',40) + card(6,'z','C6','/channel/UC6')
    HID = {'hidden':[{'k':'word','n':'كرة'},{'k':'channel','n':'مطبخ امي','h':''},{'k':'channel','n':'Other name','h':'channel/uc6'}],'watched':True,'seen':['55555555555']}
    gone = "[1,2,3,4,5,6].map(i=>getComputedStyle(document.getElementById('r'+i)).display=='none'?i:0).filter(Boolean)"
    g = page('m.youtube.com', '<meta charset=utf-8>' + BAR + LIST, '/', True, {'clean':HID}); ev = g.evaluate; g.wait_for_timeout(200); assert ev(gone) == [1,3,4,5,6], ev(gone)
    assert ev("__deraCmd('channel','https://m.youtube.com/watch?v=33333333333&pp=x')") == {'n':'مطبخ أمي','h':'@kitchen','t':'طبخ'} and ev("__deraCmd('channel','https://a.com/')") is None
    first = ev("new Promise(function(d){var x=document.createElement('div');x.innerHTML=r1.outerHTML.replace(/id=\"?\\w+\"?/g,'').replace(/ data-dera-gone(=\"\")?/g,'');document.body.append(x);requestAnimationFrame(function(){requestAnimationFrame(function(){d(getComputedStyle(x.firstChild).display)})})})"); assert first == 'none', first
    ev("document.querySelector('#k2 h3').textContent='كرة القدم'"); g.wait_for_timeout(100); assert 2 in ev(gone); ev("document.querySelector('#k2 h3').textContent='فكرة'"); g.wait_for_timeout(100); assert 2 not in ev(gone)
    ev("j=>__deraCmd('clean',j)", json.dumps({'hidden':[],'watched':True,'seen':[]})); assert ev(gone) == [4]; ev("__deraCmd('seen','22222222222')"); assert ev(gone) == [2,4]; ev("j=>__deraCmd('clean',j)", json.dumps({'hidden':[],'watched':False,'seen':[]})); assert ev(gone) == []
    ev("j=>__deraCmd('clean',j)", json.dumps(HID)); ev("history.pushState(0,'','/watch?v=1')"); g.wait_for_timeout(2700); assert ev(gone) == [1,3,6], ev(gone); ev("history.pushState(0,'','/results?search_query=x')"); g.wait_for_timeout(2700); assert ev(gone) == []; assert not g.errs, g.errs
    # the music taken out on the sound's way to the player. The app is played by one that makes everything half as loud
    import subprocess
    if not os.path.exists('build/a.webm'):
        subprocess.run(['ffmpeg','-v','error','-y','-f','lavfi','-i','sine=f=300:d=24','-ac','2','-ar','48000','-c:a','libopus','-b:a','96k','-dash','1','-cluster_time_limit','4000','build/a.webm'], check=True)
        subprocess.run(['ffmpeg','-v','error','-y','-f','lavfi','-i','sine=f=300:d=6','-ac','1','-ar','48000','-c:a','libopus','-b:a','48k','-dash','1','build/a1.webm'], check=True)
        subprocess.run(['ffmpeg','-v','error','-y','-f','lavfi','-i','sine=f=300:d=6','-ac','6','-ar','48000','-c:a','libopus','-dash','1','build/a6.webm'], check=True)
    HALF = '''window.done={};window.asked=[];window.less=0;_dera.voiceless=function(){less++};_dera.voice=function(k,g,a,hurry,t){(window.hurried=window.hurried||[]).push(hurry);var d=Uint8Array.fromBase64(t);asked.push([k,g,d.length/192-a/48,a/48]);setTimeout(function(){d=d.slice(0,d.length-4*a);var x=new Int16Array(d.buffer);for(var i=0;i<x.length;i++)x[i]/=2;done[k]=d.toBase64();__deraCmd('voiced',(window.bad?'-':'+')+k)},window.slow||40)};_dera.voiced=function(k){var t=done[k];delete done[k];return t||''};
window.given=0;window.out=[];var A=SourceBuffer.prototype.appendBuffer;SourceBuffer.prototype.appendBuffer=function(b){given++;out.push(new Uint8Array(b.buffer||b,b.byteOffset||0,b.byteLength).slice());return A.call(this,b)};var R=Object.getOwnPropertyDescriptor(SourceBuffer.prototype,'buffered').get;window.really=function(){var r=R.call(sb);return Array.from({length:r.length},function(_,k){return [Math.round(r.start(k)*10)/10,Math.round(r.end(k)*10)/10]})};'''
    MSE = '''<!doctype html><video id=v></video><script>function wait(ms){return new Promise(r=>setTimeout(r,ms))}
async function open_(type){window.log=[];window.ms=new MediaSource();v.src=URL.createObjectURL(ms);await new Promise(r=>ms.onsourceopen=r);window.sb=ms.addSourceBuffer(type||'audio/webm; codecs="opus"');['updatestart','update','updateend','abort','error'].forEach(n=>sb.addEventListener(n,()=>log.push(n)))}
function put(d){return new Promise(r=>{sb.addEventListener('updateend',r,{once:true});sb.appendBuffer(d)})}
async function file(n){return new Uint8Array(await (await fetch('/'+n)).arrayBuffer())}
function clusters(d){var o=[];for(var i=0;i<d.length-3;i++)if(d[i]==0x1f&&d[i+1]==0x43&&d[i+2]==0xb6&&d[i+3]==0x75)o.push(i);return o}
function have(){return Array.from({length:sb.buffered.length},(_,k)=>[Math.round(sb.buffered.start(k)*10)/10,Math.round(sb.buffered.end(k)*10)/10])}</script>'''
    def sound(conf):
        c = b.new_context(); g = c.new_page(); g.errs = []; g.on('pageerror', lambda e: g.errs.append(str(e)))
        def h(r):
            n = r.request.url.split('/')[-1]
            r.fulfill(body=open('build/' + n,'rb').read(), content_type='audio/webm') if n.endswith('.webm') else r.fulfill(body=MSE, content_type='text/html')
        c.route('**/*', h); g.add_init_script('window.__tube=1;window.__conf=' + json.dumps(conf) + ';' + MOCK + HALF + SRC); g.goto('https://m.youtube.com/watch?v=1'); return g
    g = sound({'voice':True}); ev = g.evaluate
    assert ev('[MediaSource.isTypeSupported(\'audio/mp4; codecs="mp4a.40.2"\'),MediaSource.isTypeSupported(\'audio/webm; codecs="opus"\'),MediaSource.isTypeSupported(\'video/mp4; codecs="avc1.4d401e"\'),MediaSource.canConstructInDedicatedWorker]') == [False,True,True,False]
    # pieces of any size, each with one end, and nothing told about the steps in between
    r = ev("(async()=>{await open_();var d=await file('a.webm'),n=0,at=0,sizes=[300,5,20000,1,90000,7000];while(at<d.length){var k=sizes[n++%6];await put(d.slice(at,at+k));at+=k}window.told=have();ms.endOfStream();await wait(1500);return [n,log.filter(x=>x=='updateend').length,log.filter(x=>x=='updatestart').length,log.includes('error'),have(),sb.updating]})()")
    assert r[0] == r[1] == r[2] and r[3:] == [False, [[0,24]], False] and ev('told') == ev('really()') == [[0,24]] and ev('ms.readyState') == 'ended', (r, ev('told'), ev('really()')); assert ev('asked[0][1]') is False and all(x[1] for x in ev('asked.slice(1)')) and ev('less') == 0
    ev('v.currentTime=12;v.play()'); g.wait_for_timeout(1200); assert ev('v.currentTime') > 12.5 and not ev('v.error')
    # many small ones while there is enough to play make few long ones, which know what follows; the page sees them at once
    r = ev("(async()=>{await open_();asked=[];var d=await file('a.webm'),at=0,behind=0;while(at<d.length){await put(d.slice(at,at+2500));at+=2500;if(have()[0]&&JSON.stringify(have())!=JSON.stringify(really()))behind++}await wait(4000);return [asked.length,behind,really(),asked.map(x=>x[2]).reduce((a,b)=>a+b),Math.max(...asked.map(x=>x[2])),asked.filter(x=>x[3]>300).length]})()")
    h = ev('hurried.slice(-asked.length)'); assert h[0] is True and h[-1] is False and h == sorted(h, reverse=True), ('the better network waits until there is time', h)
    assert r[0] < 14 and r[1] > 20 and r[2] == [[0,24]] and abs(r[3] - 24000) < 60 and r[4] > 4000 and r[5] >= r[0] - 2, r
    # busy to the page from the moment it hands something over, and refusing what a player refuses then
    assert ev("(async()=>{await open_();var d=await file('a.webm'),o=[];sb.appendBuffer(d);o.push(sb.updating);[()=>sb.appendBuffer(d),()=>sb.remove(0,1),()=>ms.endOfStream()].forEach(f=>{try{f();o.push('taken')}catch(e){o.push(e.name)}});await new Promise(r=>sb.onupdateend=r);o.push(sb.updating);await new Promise(r=>{sb.onupdateend=r;sb.remove(0,5)});o.push(have());return o})()") == [True,'InvalidStateError','InvalidStateError','InvalidStateError',False,[[5,24]]]
    # to another place in the middle of the work, at every moment of it
    for ms in (0, 5, 30, 60, 90, 150, 200):
        r = ev("(async m=>{await open_();asked=[];var d=await file('a.webm'),c=clusters(d);await put(d.slice(0,c[0]));log=[];sb.appendBuffer(d.slice(c[0],c[3]));await wait(m);var was=sb.updating;sb.abort();var now=sb.updating;await wait(0);var told=log.slice();log=[];await put(d.slice(c[4],c[5]));await wait(300);return [was,now,told.filter(x=>x=='updateend').length,log,have(),sb.updating,ms.readyState]})", ms)
        assert r[1] is False and r[2] == 1 and r[3] == ['updatestart','update','updateend'] and r[4][-1][1] - r[4][-1][0] > 3 and r[5:] == [False,'open'], (ms, r)
        assert ev('asked[asked.length-1][1]') is False or ev('asked.length') > 1
    # one voice alone is one channel; six are left as they are and told about
    assert ev("(async()=>{await open_();await put(await file('a1.webm'));return have()})()") == [[0,6]] and ev('less') == 0
    assert ev("(async()=>{asked=[];await open_();await put(await file('a6.webm'));return [have(),asked.length,less]})()") == [[[0,6]],0,1]
    # the app can't: the sound as it was, and told once
    assert ev("(async()=>{bad=1;less=0;await open_();await put(await file('a.webm'));return [have(),less]})()") == [[[0,24]],1]; assert not g.errs, g.errs
    # turned off, nothing is touched
    g = sound({'voice':False}); assert g.evaluate("(async()=>{await open_();await put(await file('a.webm'));return [have(),asked.length,given,MediaSource.isTypeSupported('audio/mp4; codecs=\"mp4a.40.2\"')]})()")[:3] == [[[0,24]],0,1]
    # the front page as a list for the app's own screen in the car: what YouTube sent about a video, or else what its page shows
    VW = lambda i, **k: {'videoWithContextRenderer': dict({'videoId': i*11, 'headline': {'runs': [{'text': 'عنوان '},{'text': i}]}, 'shortBylineText': {'runs': [{'text': 'قناة '+i}]}, 'lengthText': {'runs': [{'text': '12:0'+i}]}, 'shortViewCountText': {'runs': [{'text': '5 آلاف مشاهدة'}]}, 'publishedTimeText': {'runs': [{'text': 'قبل يومين'}]}}, **k)}
    LK = {'lockupViewModel': {'contentId': '4'*11, 'contentType': 'LOCKUP_CONTENT_TYPE_VIDEO', 'metadata': {'lockupMetadataViewModel': {'title': {'content': 'جديد 4'}, 'metadata': {'contentMetadataViewModel': {'metadataRows': [{'metadataParts': [{'text': {'content': 'قناة 4'}}]}, {'metadataParts': [{'text': {'content': '9 مشاهدات'}}, {'text': {'content': 'قبل ساعة'}}]}]}}}}, 'contentImage': {'thumbnailViewModel': {'overlays': [{'thumbnailBottomOverlayViewModel': {'badges': [{'thumbnailBadgeViewModel': {'text': '1:02:03', 'badgeStyle': 'THUMBNAIL_OVERLAY_BADGE_STYLE_DEFAULT'}}], 'progressBar': {'thumbnailOverlayProgressBarViewModel': {'startPercent': 40}}}}]}}}}
    DATA = {'contents': {'x': [VW('1'), VW('2', lengthText=None, thumbnailOverlays=[{'thumbnailOverlayTimeStatusRenderer': {'style': 'LIVE', 'text': {'runs': [{'text': 'مباشر'}]}}}]), VW('3', thumbnailOverlays=[{'thumbnailOverlayResumePlaybackRenderer': {'percentDurationWatched': 63}}]), LK]}, 'pad': 'x'*6000}
    CARD = "function card(i,t){return '<ytm-rich-item-renderer><ytm-video-with-context-renderer><a href=\"/watch?v='+String(i).repeat(11).slice(0,11)+'&pp=x\"><img></a><h3>'+(t||'page '+i)+'</h3><div class=ytm-badge-and-byline-item-byline>By '+i+' • 3 views</div><span>4:05</span></ytm-video-with-context-renderer></ytm-rich-item-renderer>'}"
    FRONT = '<!doctype html><meta charset=utf-8><body style="margin:0"><script>' + CARD + ';var ytInitialData=' + json.dumps(json.dumps(DATA)) + ';</script><div id=list></div><script>list.innerHTML=[1,2,3,4,5].map(function(i){return card(i)}).join("")+\'<ytm-shorts-lockup-view-model><a href="/shorts/99999999999">s</a></ytm-shorts-lockup-view-model>\';document.querySelectorAll("ytm-rich-item-renderer").forEach(function(x){x.style.cssText="display:block;height:500px"});var late=0;addEventListener("scroll",function(){if(scrollY+innerHeight>document.documentElement.scrollHeight-50&&!late){late=1;setTimeout(function(){JSON.parse(more6);list.insertAdjacentHTML("beforeend",card(6)+card(7))},300)}})</script>'
    g = page('m.youtube.com', FRONT, '/', True, {'car':True,'front':True}); ev = g.evaluate; ev('d=>{more6=d}', json.dumps({'onResponseReceivedActions': [VW('6')], 'pad': 'x'*6000})); g.wait_for_timeout(900); f = json.loads(ev('__front')[-1])
    assert [x['i'][0] for x in f] == list('12345'), f
    assert f[0] == {'i':'1'*11,'t':'عنوان 1','c':'قناة 1','d':'12:01','m':'5 آلاف مشاهدة · قبل يومين'} and f[1]['l'] is True and 'd' not in f[1] and f[2]['p'] == 63, f
    assert f[3] == {'i':'4'*11,'t':'جديد 4','c':'قناة 4','d':'1:02:03','m':'9 مشاهدات · قبل ساعة','p':40} and f[4] == {'i':'5'*11,'t':'page 5','c':'By 5','d':'4:05'}, f
    # nearing the end asks for more, which the page brings when it is scrolled; nothing is said twice
    n = len(ev('__front')); g.wait_for_timeout(1500); assert len(ev('__front')) == n; ev("__deraCmd('more')"); g.wait_for_timeout(1800); f = json.loads(ev('__front')[-1]); assert [x['i'][0] for x in f] == list('1234567') and f[5]['t'] == 'عنوان 6' and f[6]['t'] == 'page 7', f
    # a hidden channel goes from it too
    ev("j=>__deraCmd('clean',j)", json.dumps({'hidden':[{'k':'channel','n':'By 5','h':''}],'watched':False,'seen':[]})); g.wait_for_timeout(1000); assert [x['i'][0] for x in json.loads(ev('__front')[-1])] == list('123467'); assert not g.errs, g.errs
    # the same for subscriptions, history and what was looked for, each by its name. The page moves its address first, and its videos later
    ev("history.pushState(0,'','/results?search_query=%D8%B2%D9%8A%D8%AA+x')"); g.wait_for_timeout(1500); n = len(ev('__front')); assert '/results زيت x' not in ev('__fname'), 'the videos of the last place'
    ev("list.style.display='none';document.body.insertAdjacentHTML('beforeend','<div id=l2>'+card(8)+card(9)+'</div>')"); g.wait_for_timeout(1000); assert ev('__fname')[-1] == '/results زيت x' and [x['i'][0] for x in json.loads(ev('__front')[-1])] == list('89'), ev('__fname')
    ev("history.pushState(0,'','/feed/history')"); ev("l2.remove();list.style.display=''"); g.wait_for_timeout(1000); assert ev('__fname')[-1] == '/feed/history'; n = len(ev('__front')); ev("history.pushState(0,'','/feed/library')"); g.wait_for_timeout(1000); assert len(ev('__front')) == n
    # on the phone, or turned off, nobody asks
    for c in ({}, {'car':True}): g = page('m.youtube.com', FRONT, '/', True, c); g.wait_for_timeout(900); assert not g.evaluate('window.__front'), c
    # searches with the words for versions without music: YouTube's own box moves without loading, and back doesn't return to the first address
    from urllib.parse import unquote_plus
    where = lambda: unquote_plus(g.url.split('youtube.com')[1])
    g = page('m.youtube.com', BAR, '/', True, {'plain':'beat'}); g.evaluate("history.pushState(0,'','/results?search_query=a+b&sp=x')"); g.wait_for_timeout(900); assert where() == '/results?search_query=a b بدون ايقاع&sp=x', where()
    g.evaluate("history.pushState(0,'','/watch?v=1')"); g.evaluate('history.back()'); g.wait_for_timeout(700); assert where().endswith('بدون ايقاع&sp=x'), where(); g.evaluate('history.back()'); g.wait_for_timeout(900); assert where() == '/', where()
    g.evaluate("__deraCmd('plain','off')"); g.evaluate("history.pushState(0,'','/results?search_query=c')"); g.wait_for_timeout(500); assert where() == '/results?search_query=c', where()
    g = page('m.youtube.com', BAR, '/results?search_query=x', True, {'plain':'music'}); g.wait_for_timeout(700); assert where() == '/results?search_query=x بدون موسيقى', where(); assert not g.errs, g.errs
    # videos that start by themselves in a list: refused there, not after a press, not on a video's page
    g = page('m.youtube.com', BAR, '/', True, {'noPreviews':True}); ev = g.evaluate; assert ev("v.muted=true,v.play().then(()=>'ok',e=>e.name)") == 'NotAllowedError' and ev('v.paused'); ev("v.setAttribute('autoplay','');v.load()"); g.wait_for_timeout(500); assert ev('v.paused')
    ev("document.body.click()"); assert ev("v.play().then(()=>'ok',e=>e.name)") == 'ok'
    g = page('m.youtube.com', BAR, '/watch?v=1', True, {'noPreviews':True}); assert g.evaluate("v.muted=true,v.play().then(()=>'ok',e=>e.name)") == 'ok'
    # allowed otherwise, but not while the small player plays: one that runs stops, and none begins
    g = page('m.youtube.com', BAR, '/', True, {'noPreviews':False}); ev = g.evaluate; ev("v.muted=true;v.loop=true;v.play()"); g.wait_for_timeout(300); assert not ev('v.paused'); ev("__deraCmd('busy',true)"); assert ev('v.paused') and ev("v.play().then(()=>'ok',e=>e.name)") == 'NotAllowedError'; ev("__deraCmd('busy',false)"); assert ev("v.play().then(()=>'ok',e=>e.name)") == 'ok'
    # small: the video is on top at its place, with a list over it, and when it was scrolled away
    WATCH = '<!doctype html><body style="margin:0"><header id=h style="height:50px">x</header><div id=box style="position:relative;z-index:1;height:232px;overflow:hidden;transform:translateZ(0)"><div id=movie_player><video id=v src=/v.webm style="position:absolute;width:412px;height:232px;left:0;top:0"></video></div></div><div id=panel style="position:fixed;z-index:9;top:0;left:0;right:0;height:400px;background:#a00">list</div><div style="height:3000px">below</div>'
    g = page('m.youtube.com', WATCH, '/watch?v=1', True); ev = g.evaluate; g.set_viewport_size({'width':412,'height':800}); ev('v.loop=true;v.play()'); g.wait_for_timeout(1200); at = ev('__player')
    TOP = "(()=>{var r=v.getBoundingClientRect(),s=getComputedStyle(v);return [r.left,r.top,r.width,r.height,s.visibility,getComputedStyle(panel).visibility]})()"
    ev("__deraCmd('alone',true)"); assert ev(TOP) == [0,50,412,232,'visible','hidden'], ev(TOP); assert all(abs(a - b) < .005 for a, b in zip(ev('__player'), at)), (ev('__player'), at)
    g.screenshot(path='build/shots/alone.png'); ev("__deraCmd('pip',true)"); assert ev(TOP)[:4] == [0,0,412,800]; ev("__deraCmd('alone',true)"); assert ev(TOP)[:4] == [0,0,412,800]; ev("__deraCmd('pip',false)"); assert ev(TOP)[:4] == [0,50,412,232], ev(TOP)
    ev("__deraCmd('alone',false)"); assert ev(TOP) == [0,50,412,232,'visible','visible'] and ev("document.querySelectorAll('[data-dera-way],[data-dera-float],[data-dera-floating]').length") == 0
    ev('scrollTo(0,900)'); g.wait_for_timeout(100); ev("__deraCmd('alone',true)"); t = ev(TOP); assert t[:3] == [0,0,412] and abs(t[3] - 231.75) < .1 and t[4] == 'visible', t; p = ev('__player'); assert p[0] == 0 and abs(p[1] - .5625) < .005, p
    ev("v.replaceWith(v.cloneNode())"); g.wait_for_timeout(600); assert ev(TOP)[:3] == [0,0,412]; ev("__deraCmd('alone',false)"); g.wait_for_timeout(100); assert ev('scrollY') == 0; assert not g.errs, g.errs
    # a player that tries again as soon as it is refused doesn't stop the page
    g = page('m.youtube.com', BAR, '/results?search_query=x', True, {'noPreviews':True}); g.evaluate("v.muted=true;window.n=0;(function again(){v.play().catch(function(){n++;again()})})();0"); g.wait_for_timeout(1500); assert 3 <= g.evaluate('n') <= 7
    # the user's next one: the page doesn't hear that the video is over, unless there is none, it repeats, or it is time to sleep
    g = page('m.youtube.com', BAR, '/watch?v=aaaaaaaaaaa', True, {'queue':True}); ev = g.evaluate; ev(SEEK); ev("window.heard=0;v.addEventListener('ended',()=>heard++)"); END = "v.currentTime=v.duration;v.play()"
    ev(END); g.wait_for_timeout(700); assert ev('window.__over') == 1 and ev('heard') == 0, ev('[window.__over,heard]')
    ev("__deraCmd('queue',false);v.currentTime=1;v.play()"); g.wait_for_timeout(200); ev(END); g.wait_for_timeout(700); assert ev('__over') == 1 and ev('heard') == 1; ev("__deraCmd('queue',true);v.currentTime=1;v.play()"); g.wait_for_timeout(200); ev("__deraCmd('again','all')"); ev(END); g.wait_for_timeout(700); assert ev('__over') == 1 and not ev('v.paused'); ev("__deraCmd('again','off')")
    # ten seconds, but not over the end
    ev("v.pause();v.currentTime=3"); g.wait_for_timeout(200); ev("__deraCmd('step',-10)"); g.wait_for_timeout(100); assert ev('v.currentTime') == 0; ev("__deraCmd('step',2)"); g.wait_for_timeout(100); assert abs(ev('v.currentTime') - 2) < .1; ev("__deraCmd('step',10)"); g.wait_for_timeout(100); assert 6.5 < ev('v.currentTime') < 7.2
    # sound only: the still in place of the picture, also small, and only on a video's page
    ev("__deraCmd('soundOnly',true)"); C2 = "(()=>{var s=getComputedStyle(v);return [s.objectPosition.split(' ')[0],/aaaaaaaaaaa.hqdefault/.test(s.backgroundImage)]})()"; assert ev(C2) == ['-10000px', True], ev(C2); ev("v.play();__deraCmd('alone',true)"); assert ev(C2) == ['-10000px', True]; ev("__deraCmd('alone',false);__deraCmd('soundOnly',false)"); assert ev(C2) == ['50%', False], ev(C2)
    # the next one comes in the small player: black until the video is there, and nothing else of the page
    g = page('m.youtube.com', '<!doctype html><body><p id=h>text</p>', '/watch?v=1', True, {'alone':True}); ev = g.evaluate; assert ev('getComputedStyle(h).visibility') == 'hidden'; ev("document.body.insertAdjacentHTML('beforeend','<div id=movie_player><video id=v src=/v.webm style=\"width:300px\"></video></div>')"); g.wait_for_timeout(600); assert ev('getComputedStyle(v).visibility+getComputedStyle(h).visibility') == 'visiblehidden'; ev("__deraCmd('alone',false)"); assert ev('getComputedStyle(h).visibility') == 'visible'; assert not g.errs, g.errs
    # the car: a front page with one large video at a time gets columns, and a list for Android Auto's player
    rich = lambda i: f'<ytm-rich-item-renderer><ytm-video-with-context-renderer><a href="/watch?v={str(i)*11}"><div style="aspect-ratio:16/9;background:#357"></div></a><h3>Video {i}</h3><ytm-badge-and-byline-renderer><span class="ytm-badge-and-byline-item-byline">Channel {i}</span></ytm-badge-and-byline-renderer></ytm-video-with-context-renderer></ytm-rich-item-renderer>'
    HOME = '<!doctype html><meta charset=utf-8><body style="margin:0;background:#0f0f0f;color:#fff"><ytm-app style="display:block;padding-top:48px"><ytm-mobile-topbar-renderer style="position:fixed;top:0;left:0;right:0;height:48px;background:#222;backdrop-filter:blur(5px)" id=bar></ytm-mobile-topbar-renderer><style>ytm-rich-item-renderer,ytm-video-with-context-renderer,ytm-rich-section-renderer{display:block}</style><div id=grid>' + ''.join(rich(i) for i in range(1, 7)) + '<ytm-rich-section-renderer id=sect>shelf</ytm-rich-section-renderer>' + ''.join(rich(i) for i in range(7, 10)) + '</div></ytm-app>'
    g = page('m.youtube.com', HOME, '/', True, {'car':True}); ev = g.evaluate; g.set_viewport_size({'width':724,'height':480}); g.wait_for_timeout(1800)
    pos = ev("[...document.querySelectorAll('ytm-rich-item-renderer')].map(e=>{var r=e.getBoundingClientRect();return [r.left,r.top,r.width,r.height].map(Math.round)})"); assert pos[0][1] == pos[1][1] == pos[2][1] < pos[3][1] and 215 < pos[0][2] < 240 and pos[0][3] < 230, pos; assert ev('sect.getBoundingClientRect().width') > 690; assert ev('getComputedStyle(bar).backdropFilter') == 'none'
    g.screenshot(path='build/shots/car_grid.png'); f = ev('__feed'); assert len(f) == 1 and len(f[0]) == 9 and f[0][0] == {'i':'11111111111','t':'Video 1','c':'Channel 1'}, f
    ev("__deraCmd('scroll',1)"); assert 380 < ev('scrollY') < 400 or ev('scrollY') == ev('document.documentElement.scrollHeight-innerHeight'), ev('scrollY'); ev("__deraCmd('scroll',-1)"); assert ev('scrollY') == 0
    g = page('m.youtube.com', HOME, '/', True); g.set_viewport_size({'width':412,'height':800}); g.wait_for_timeout(1800); assert g.evaluate("document.querySelectorAll('[data-dera-grid]').length") == 0 and len(g.evaluate('__feed')[0]) == 9
    # the car: the video has the whole page, however YouTube's own is made, and what it puts under it goes to the app
    row = lambda i: f'<ytm-video-with-context-renderer style="display:flex;gap:10px;margin:8px"><a href="/watch?v={str(i)*11}" onclick="event.preventDefault();history.pushState(0,\'\',this.href)" style="width:46%"><div style="aspect-ratio:16/9;background:#735"></div></a><h3 style="font:14px sans-serif;margin:0;flex:1">Related video number {i}</h3></ytm-video-with-context-renderer>'
    WPAGE = '<!doctype html><meta charset=utf-8><body style="margin:0;background:#0f0f0f;color:#fff"><ytm-app style="display:block;padding-top:48px"><div id=pc style="position:sticky;top:48px;z-index:3;height:371px;overflow:hidden;transform:translateZ(0)"><div id=movie_player style="width:660px;height:371px;position:relative"><video id=v src=/v.webm loop style="position:absolute;width:660px;height:371px"></video></div></div><p id=text>text</p>' + ''.join(row(i) for i in range(1, 9)) + '</ytm-app>'
    g = page('m.youtube.com', WPAGE, '/watch?v=11111111111', True, {'car':True}); ev = g.evaluate; g.set_viewport_size({'width':800,'height':480}); ev('v.play()'); g.wait_for_timeout(1900)
    ST = "(()=>{var r=v.getBoundingClientRect(),s=getComputedStyle(v);return [r.left,r.top,r.width,r.height,s.visibility,s.objectFit,getComputedStyle(text).visibility]})()"
    assert ev(ST) == [0,0,800,480,'visible','cover','hidden'], ev(ST); ev("__deraCmd('fill','contain')"); g.wait_for_timeout(500); assert ev(ST)[5] == 'contain'; r = ev('__related')[-1]; assert len(r) == 7 and r[0] == {'i':'22222222222','t':'Related video number 2'}, r
    ev("__deraCmd('alone',true)"); assert ev(ST)[3] != 480; ev("__deraCmd('alone',false)"); assert ev(ST)[:4] == [0,0,800,480]; ev("__deraCmd('pip',true)"); assert ev(ST)[:4] == [0,0,800,480]; ev("__deraCmd('pip',false)"); assert ev("document.documentElement.getAttribute('data-dera-floating')") == 'stage'
    ev("window.same=1"); assert ev("__deraCmd('choose','33333333333')") is True; g.wait_for_timeout(1900); assert ev('location.search') == '?v=33333333333' and ev('window.same') == 1; assert ev("__deraCmd('choose','zzzzzzzzzzz')") is False
    ev("history.pushState(0,'','/')"); g.wait_for_timeout(500); assert ev(ST)[6] == 'visible' and ev(ST)[2] == 660; ev("history.pushState(0,'','/watch?v=1')"); g.wait_for_timeout(500); assert ev(ST)[:4] == [0,0,800,480]; ev("__deraCmd('car',false)"); assert ev(ST)[6] == 'visible' and ev("document.querySelectorAll('[data-dera-way],[data-dera-float],[data-dera-floating]').length") == 0; assert not g.errs, g.errs
    g = page('m.youtube.com', '<!doctype html><body><p id=text>text</p>', '/watch?v=1', True, {'car':True}); g.wait_for_timeout(600); assert g.evaluate("getComputedStyle(text).visibility") == 'hidden'
    # said aloud: the first video found, and an empty answer when there is none
    g = page('m.youtube.com', '<ytm-video-with-context-renderer><a href="/shorts/sssssssssss">s</a></ytm-video-with-context-renderer>' + row(4), '/results?search_query=x', True, {'pick':True}); g.wait_for_timeout(900); assert g.evaluate('__picked') == ['44444444444']
    # kinds of video without a chip for them
    KIND = "[MediaSource.isTypeSupported('video/webm; codecs=\"vp9\"'),MediaSource.isTypeSupported('video/mp4; codecs=\"av01.0.05M.08\"'),MediaSource.isTypeSupported('audio/webm; codecs=\"opus\"'),v.canPlayType('video/webm; codecs=\"vp09.00.10.08\"')]"
    plain = page('m.youtube.com', BAR, '/', True).evaluate(KIND); g = page('m.youtube.com', BAR, '/', True, {'slow':['av01']}); assert g.evaluate(KIND) == [plain[0], False, plain[2], plain[3]] and plain[:3] == [True]*3, plain
    g = page('m.youtube.com', BAR, '/', True, {'slow':['av01','vp0?9']}); assert g.evaluate(KIND) == [False, False, True, '']; assert g.evaluate("navigator.mediaCapabilities.decodingInfo({type:'media-source',video:{contentType:'video/mp4; codecs=\"av01.0.05M.08\"',width:640,height:360,bitrate:1e6,framerate:30}}).then(r=>r.supported)") is False
    # nothing of the player heard yet, and asked to play
    g = page('m.youtube.com', BAR, '/watch?v=1', True); g.evaluate("movie_player.playVideo=function(){window.asked=1};__deraCmd('play')"); assert g.evaluate('asked') == 1
    # turned on its side during a video, and back
    g = page('m.youtube.com', BAR, '/watch?v=1', True); ev = g.evaluate; cd = g.context.new_cdp_session(g)
    turn = lambda w, h, t: (cd.send('Emulation.setDeviceMetricsOverride', {'width':w,'height':h,'deviceScaleFactor':1,'mobile':True,'screenOrientation':{'type':t,'angle':90 if w>h else 0}}), g.wait_for_timeout(900))
    turn(412, 915, 'portraitPrimary'); ev('v.loop=true;v.play()'); g.wait_for_timeout(300); turn(915, 412, 'landscapePrimary'); print('turned', ev('!!document.fullscreenElement'), ev('screen.orientation.type'))
    turned = ev('!!document.fullscreenElement'); turn(412, 915, 'portraitPrimary'); assert not ev('!!document.fullscreenElement')
    # a site that stops the video in a small window, the way YouTube does
    SPY = "setInterval(function(){if(outerWidth*outerHeight<screen.width*screen.height*.5&&!v.paused){window.stops=(window.stops||0)+1;v.pause()}},100);"
    g = page('m.youtube.com', PAGE + '<script>'+SPY+'</script>'); ev = g.evaluate
    ev('v.loop=true;v.play()'); g.wait_for_timeout(400); g.set_viewport_size({'width':300,'height':169})
    cd = g.context.new_cdp_session(g); cd.send('Emulation.setDeviceMetricsOverride', {'width':300,'height':169,'deviceScaleFactor':1,'mobile':False,'screenWidth':412,'screenHeight':915})
    ev("__deraCmd('away',true);__deraCmd('pip',true)"); g.wait_for_timeout(1500); assert ev('[screen.width,innerWidth,outerWidth]') == [412,300,412], ev('[screen.width,innerWidth,outerWidth]')
    assert not ev('v.paused') and not ev('window.stops'), ev('window.stops')
    # the window is put away with the headphones: the page grows back out of sight, a site that stops then is started again at once
    cd.send('Emulation.setDeviceMetricsOverride', {'width':412,'height':800,'deviceScaleFactor':1,'mobile':False,'screenWidth':412,'screenHeight':915}); g.wait_for_timeout(10500)
    ev("__deraCmd('away',true);__deraCmd('pip',false);__deraCmd('away',true);v.pause()"); g.wait_for_timeout(900); assert not ev('v.paused') and ev("document.querySelectorAll('[data-dera-way],[data-dera-float]').length") == 0
    # paused by the user in the small window it stays paused
    ev("__deraCmd('pause');__deraCmd('away',true)"); g.wait_for_timeout(1500); assert ev('v.paused')
    # a site that insists on stopping: three tries, then silence instead of stutter; the play button gives it another chance
    g = page('m.youtube.com', PAGE + "<script>window.stops=0;v.addEventListener('playing',function(){if(window.bad)setTimeout(function(){stops++;v.pause()},50)})</script>"); ev = g.evaluate
    ev('v.loop=true;v.play()'); g.wait_for_timeout(400); ev("bad=1;__deraCmd('away',true);v.pause()"); g.wait_for_timeout(9000); n = ev('stops'); g.wait_for_timeout(5000)
    assert n == 3 == ev('stops') and ev('v.paused'), (n, ev('stops')); assert 'gave up' in ev('__notes')[-1], ev('__notes')
    ev("bad=0;__deraCmd('play')"); g.wait_for_timeout(500); assert not ev('v.paused')
    # the floating window: the video alone, whatever the page around it does
    g = page('m.youtube.com', '<!doctype html><body><header id=h style="position:fixed;z-index:99">x</header><div style="transform:translateY(40px);overflow:hidden;width:200px;height:50px;opacity:.9"><div id=movie_player><video id=v src=/v.webm style="position:absolute;width:300px"></video></div></div>'); ev = g.evaluate
    ev('v.play()'); g.wait_for_timeout(500); assert ev('__media')[-1][4:6] == [640, 360], ev('__media')[-1]
    g.set_viewport_size({'width':300,'height':170}); ev("__deraCmd('pip',true)"); g.wait_for_timeout(100)
    B = "(()=>{var r=v.getBoundingClientRect();return [r.left,r.top,r.width,r.height,getComputedStyle(h).visibility,getComputedStyle(v).visibility]})()"
    assert ev(B) == [0,0,300,170,'hidden','visible'], ev(B)
    ev("v.replaceWith(v.cloneNode())"); g.wait_for_timeout(600); assert ev(B)[2:4] == [300,170], 'new video element'
    ev("__deraCmd('pip',false)"); assert ev("getComputedStyle(h).visibility") == 'visible' and ev("document.querySelectorAll('[data-dera-way],[data-dera-float]').length") == 0
    g = page('embed.com', '<p id=h>x</p><iframe id=i src="https://frame.com/frame" allow="autoplay" style="width:100px"></iframe>'); g.wait_for_timeout(300)
    f = [x for x in g.frames if 'frame.com' in x.url][0]; f.evaluate('v.play()'); g.wait_for_timeout(300); g.evaluate("__deraCmd('pip',true)"); g.wait_for_timeout(1000)
    assert g.evaluate("i.getBoundingClientRect().width") == 800 and f.evaluate("v.getBoundingClientRect().width") == 800 and g.evaluate("getComputedStyle(h).visibility") == 'hidden'
    # the phone's own front page: faces, large stills and channels from what YouTube sends, the rest from the page
    def vid(i, t): return {'videoWithContextRenderer': {'videoId': i, 'headline': {'runs': [{'text': t}]}, 'shortBylineText': {'runs': [{'text': 'قناة', 'navigationEndpoint': {'browseEndpoint': {'browseId': 'UCx', 'canonicalBaseUrl': '/@qanat'}}}]}, 'lengthText': {'runs': [{'text': '12:34'}]}, 'thumbnail': {'thumbnails': [{'url': 'https://i.ytimg.com/vi/%s/hqdefault.jpg' % i, 'width': 480}, {'url': 'https://i.ytimg.com/vi/%s/hq720.jpg?sqp=1' % i, 'width': 720}, {'url': 'https://i.ytimg.com/vi/%s/max.jpg' % i, 'width': 1920}]}, 'channelThumbnail': {'channelThumbnailWithLinkRenderer': {'thumbnail': {'thumbnails': [{'url': '//yt3.ggpht.com/a=s68', 'width': 68}]}}}}}
    LOCK = {'lockupViewModel': {'contentId': 'aaaaaaaaaa5', 'contentType': 'LOCKUP_CONTENT_TYPE_VIDEO', 'contentImage': {'thumbnailViewModel': {'image': {'sources': [{'url': 'https://i.ytimg.com/vi/aaaaaaaaaa5/hq720.jpg', 'width': 720}]}}}, 'metadata': {'lockupMetadataViewModel': {'title': {'content': 'خامس'}, 'image': {'decoratedAvatarViewModel': {'avatar': {'avatarViewModel': {'image': {'sources': [{'url': 'https://yt3.ggpht.com/b'}]}}}, 'rendererContext': {'commandContext': {'onTap': {'innertubeCommand': {'browseEndpoint': {'browseId': 'UCfive', 'canonicalBaseUrl': '/@five'}}}}}}}, 'metadata': {'contentMetadataViewModel': {'metadataRows': [{'metadataParts': [{'text': {'content': 'الخامسة'}}]}, {'metadataParts': [{'text': {'content': '5 آلاف'}}, {'text': {'content': 'قبل يوم'}}]}]}}}}}}
    data = json.dumps({'contents': [vid('aaaaaaaaaa%d' % i, 'فيديو %d' % i) for i in range(1, 5)] + [LOCK], 'pad': 'x' * 5000}, ensure_ascii=False)
    CARDS = ''.join('<ytm-video-with-context-renderer><a href="/watch?v=aaaaaaaaaa%d"><i>p</i></a><h3>عنوان</h3>%s</ytm-video-with-context-renderer>' % (i, '<a href="/@dom"><yt-avatar-shape><img src="https://yt3.ggpht.com/dom"></yt-avatar-shape></a>' if i == 6 else '') for i in range(1, 7))
    PHONE = '<!doctype html><meta charset=utf-8><body><ytm-feed-filter-chip-bar-renderer><ytm-chip-cloud-chip-renderer id=k1 aria-selected=true><button role=tab>الكل</button></ytm-chip-cloud-chip-renderer><ytm-chip-cloud-chip-renderer id=k2><button role=tab id=k2b> موسيقى </button></ytm-chip-cloud-chip-renderer></ytm-feed-filter-chip-bar-renderer><div id=list>' + CARDS + '</div><script>JSON.parse(' + json.dumps(data) + ');k2b.onclick=function(){k1.removeAttribute("aria-selected");k2.setAttribute("aria-selected","true");setTimeout(function(){list.innerHTML=list.innerHTML.replace(/aaaaaaaaaa/g,"cccccccccc")},300)}</script>'
    g = page('m.youtube.com', PHONE, '/', True, {'front': True}); ev = g.evaluate; g.wait_for_timeout(1500); f = json.loads(ev('__front[__front.length-1]'))
    assert [x['i'][-1] for x in f] == list('123456') and f[0] == {'i': 'aaaaaaaaaa1', 't': 'فيديو 1', 'c': 'قناة', 'd': '12:34', 'a': 'https://yt3.ggpht.com/a=s68', 'h': '/@qanat', 'u': 'https://i.ytimg.com/vi/aaaaaaaaaa1/hq720.jpg?sqp=1'}, f[0]
    assert f[4]['c'] == 'الخامسة' and f[4]['h'] == '/@five' and f[4]['a'] == 'https://yt3.ggpht.com/b' and f[4]['m'] == '5 آلاف · قبل يوم' and f[5]['h'] == '/@dom' and f[5]['a'] == 'https://yt3.ggpht.com/dom' and 'u' not in f[5], f[4:]
    assert ev('__chips') == [[{'t': 'الكل', 'on': True}, {'t': 'موسيقى', 'on': False}]], ev('__chips')
    n = ev('__front.length'); g.wait_for_timeout(1500); assert ev('__front.length') == n; assert ev("__deraCmd('chip',1)") is True; g.wait_for_timeout(1500); assert json.loads(ev('__front[__front.length-1]'))[0]['i'] == 'cccccccccc1' and ev('__chips[__chips.length-1][1].on') and ev("__deraCmd('chip',9)") is False
    # resting, it says nothing and does nothing; awake again it is up to date at once
    ev("__deraCmd('rest',true)"); n = ev('__front.length'); ev("list.innerHTML=list.innerHTML.replace(/cccccccccc/g,'dddddddddd')"); g.wait_for_timeout(1500); assert ev('__front.length') == n; ev("__deraCmd('rest',false)"); g.wait_for_timeout(700); assert json.loads(ev('__front[__front.length-1]'))[0]['i'] == 'dddddddddd1'
    r = ev("__deraCmd('probe')"); assert r['ids'] == 6 and r['titles'] == 6 and r['chips'] == 2 and r['ads'] == 0 and r['bar'] == 0 and r['first'] == 'dddddddddd1' and r['tags']['ytm-video-with-context-renderer'] == 6 and 'share' in r, r
    g = page('m.youtube.com', PHONE, '/results?search_query=x', True, {'front': True}); g.wait_for_timeout(1500); assert g.evaluate('window.__front') is None and g.evaluate('window.__chips') is None
    # the network is back: a page with nothing on it begins anew, one with something doesn't
    g = page('m.youtube.com', '<p>offline</p>', '/', True); g.evaluate("window.kept=1;__deraCmd('online')"); g.wait_for_timeout(6000); assert g.evaluate('window.kept') is None
    g = page('m.youtube.com', PHONE, '/', True); g.evaluate("window.kept=1;__deraCmd('online')"); g.wait_for_timeout(6000); assert g.evaluate('window.kept') == 1
    # the front page as the phone's own check found it: two videos, a playlist, short ones and a post, and the rest only once its end is seen
    def lock(i, extra='', kind=''): return '<ytm-rich-item-renderer><yt-lockup-view-model><a class="yt-lockup-view-model__content-image" href="/watch?v=cccccccccc%s%s"><yt-thumbnail-view-model><yt-thumbnail-badge-view-model>12:34</yt-thumbnail-badge-view-model></yt-thumbnail-view-model></a><yt-lockup-metadata-view-model><h3><a href="/watch?v=cccccccccc%s">فيديو %s</a></h3><yt-content-metadata-view-model><div class="yt-content-metadata-view-model__metadata-row"><span>قناة %s</span></div></yt-content-metadata-view-model></yt-lockup-metadata-view-model></yt-lockup-view-model></ytm-rich-item-renderer>' % (i, extra, i, i, i)
    REAL = '<!doctype html><meta charset=utf-8><body style="margin:0"><ytm-app><ytm-browse><ytm-rich-grid-renderer id=grid>' + lock('1') + '<ytm-rich-section-renderer>' + ''.join('<ytm-shorts-lockup-view-model><a href="/shorts/ddddddddd%02d">s</a></ytm-shorts-lockup-view-model>' % i for i in range(4)) + '</ytm-rich-section-renderer>' + lock('2') + lock('3', '&list=RDabc') + '<ytm-backstage-post-renderer>post</ytm-backstage-post-renderer><ytm-continuation-item-renderer id=end style="display:block;height:80px"></ytm-continuation-item-renderer></ytm-rich-grid-renderer></ytm-browse></ytm-app><script>window.rounds=0;document.querySelectorAll("ytm-rich-item-renderer").forEach(x=>x.style.cssText="display:block;height:330px");new IntersectionObserver(function(e){if(!e[0].isIntersecting||rounds>2)return;rounds++;setTimeout(function(){var h="";for(var i=0;i<MANY;i++)h+=ONE.split("cccccccccc0").join("cccccccc"+(rounds*100+i)).split("فيديو 0").join("فيديو "+rounds+"-"+i);end.insertAdjacentHTML("beforebegin",h);document.querySelectorAll("ytm-rich-item-renderer").forEach(x=>x.style.cssText="display:block;height:330px")},300)}).observe(end)</script>'
    REAL = REAL.replace('<script>window.rounds', '<script>var ONE=' + json.dumps(lock('0')) + ',MANY=10;window.rounds', 1)
    g = page('m.youtube.com', REAL, '/', True, {'front': True}); ev = g.evaluate; g.set_viewport_size({'width': 400, 'height': 600}); g.wait_for_timeout(700); assert ev('window.__front') is None, 'not with three'; g.wait_for_timeout(2500); f = json.loads(ev('__front[0]'))
    assert len(f) == 13 and f[0]['i'] == 'cccccccccc1' and f[0]['c'] == 'قناة 1' and f[0]['d'] == '12:34' and f[2].get('x') == 'RDabc' and 'x' not in f[0] and not any(x['i'].startswith('ddd') for x in f), (len(f), f[:3])
    r = ev("__deraCmd('probe')"); assert r['videos'] == 13 and r['names'] == 13 and r['cards'] == 17, r
    g = page('m.youtube.com', REAL.replace('MANY=10', 'MANY=0'), '/', True, {'front': True}); g.wait_for_timeout(5000); assert g.evaluate('window.__front') is None; g.wait_for_timeout(5500); assert len(json.loads(g.evaluate('__front[0]'))) == 3, 'what there is, when no more comes'
    # the first time ever nothing is on the screen meanwhile: then the first ones are said at once, and the rest follows
    g = page('m.youtube.com', REAL, '/', True, {'front': True, 'bare': True}); ev = g.evaluate; g.set_viewport_size({'width': 400, 'height': 600}); g.wait_for_timeout(800); assert len(json.loads(ev('__front[0]'))) == 3; g.wait_for_timeout(3000); assert len(json.loads(ev('__front[__front.length-1]'))) >= 13 and ev('window.__none') is None
    # without a video at all, as for who isn't signed in, that is said soon and once; and what comes later is still read
    BLANK = '<!doctype html><meta charset=utf-8><body><ytm-app><ytm-browse id=br><p>ابحث لتبدأ</p></ytm-browse></ytm-app>'
    g = page('m.youtube.com', BLANK, '/', True, {'front': True}); ev = g.evaluate; g.wait_for_timeout(900); assert ev('window.__none') is None; g.wait_for_timeout(2600); assert ev('__none') == ['/'] and ev('window.__front') is None, ev('window.__none')
    ev('h=>{br.innerHTML=h}', ''.join(lock(str(i)) for i in range(9))); g.wait_for_timeout(1500); assert len(json.loads(ev('__front[0]'))) == 9 and ev('__none') == ['/'] and not g.errs, g.errs
    g = page('m.youtube.com', BLANK.replace('ytm-browse', 'p'), '/', True, {'front': True}); g.wait_for_timeout(3000); assert g.evaluate('window.__none') is None, 'not there yet'
    # opening a video on a page that is there already: tried past the app's own way, and forgotten by a page that loads anew
    g = page('m.youtube.com', '<ytm-app></ytm-app><script>window.kept=1;window.addEventListener("popstate",function(){window.popped=location.search})</script>', '/watch?v=aaaaaaaaaa1', True); ev = g.evaluate; ev("__deraCmd('trial','state aaaaaaaaaa2')"); assert ev('popped') == '?v=aaaaaaaaaa2' and ev("__deraCmd('probe').trial") == 'state aaaaaaaaaa2' and ev('kept') == 1
    ev("__deraCmd('trial','link aaaaaaaaaa3')"); g.wait_for_timeout(1200); assert g.url.endswith('v=aaaaaaaaaa3') and ev("__deraCmd('probe').trial") == '' and ev('window.__watch') is None
    # "Share" is the app's
    SH = '''<!doctype html><meta charset=utf-8><title>فيديو - YouTube</title><body><script>window.own=0;addEventListener('click',function(e){if(e.target.closest('button'))own++})</script><button id=s1 aria-label="مشاركة"><span>مشاركة</span></button><button id=s2><span> Share </span></button><button id=o>مشاركات</button>
<ytm-menu-item><button id=m>مشاركة</button></ytm-menu-item><ytm-video-with-context-renderer><button id=k>Share</button></ytm-video-with-context-renderer>'''
    g = page('m.youtube.com', SH, '/watch?v=aaaaaaaaaa1', True); ev = g.evaluate; g.click('#s1 span'); g.click('#s2'); assert ev('__shared') == [['https://m.youtube.com/watch?v=aaaaaaaaaa1','فيديو']] * 2 and ev('own') == 0
    for x in 'omk': g.click('#' + x)
    assert ev('own') == 3 and len(ev('__shared')) == 2
    assert ev("navigator.share({url:'/watch?v=aaaaaaaaaa2',title:'ب'}).then(()=>1)") == 1 and ev('__shared')[-1] == ['https://m.youtube.com/watch?v=aaaaaaaaaa2','ب'] and ev("navigator.share({}).catch(e=>e.name)") == 'TypeError'
    g = page('m.youtube.com', SH, '/', True); g.click('#s1'); assert g.evaluate('own') == 1 and not g.evaluate('window.__shared')
    g = page('m.youtube.com', SH, '/watch?v=aaaaaaaaaa1', True, {'car':True}); g.click('#s1'); assert g.evaluate('own') == 1 and not g.evaluate('window.__shared')
    # reading view
    text = ''.join(f'<p>هذه فقرة طويلة رقم {i} من المقال، وفيها كلام كثير، يكفي ليعرف القارئ أن هذا نص حقيقي، وليس قائمة أو إعلانًا.</p>' for i in range(12))
    g = page('news.com', '<!doctype html><html lang=ar dir=rtl><meta charset=utf-8><title>عنوان الخبر</title><body><nav><a href=/a>قائمة</a></nav><article><h1>عنوان الخبر</h1>'+text+'</article><aside>إعلان جانبي</aside>'); ev = g.evaluate
    assert ev("__deraCmd('reader')") == 'load'
    ev(open('assets/readability.js').read() + ';0'); assert ev("__deraCmd('reader')") == 'on'
    t = ev("document.getElementById('dera-reader').shadowRoot.querySelector('main').innerText"); assert 'رقم 11' in t and 'إعلان جانبي' not in t and t.count('عنوان الخبر') == 1, t[:200]
    g.screenshot(path='build/shots/reader.png'); assert ev("__deraCmd('reader')") == 'off' and ev("document.querySelectorAll('article p').length") == 12
    g = page('empty.com', '<p>hi</p>'); g.evaluate(open('assets/readability.js').read() + ';0'); assert g.evaluate("__deraCmd('reader')") == 'none'
    b.close(); print('shield ok')
