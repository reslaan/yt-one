import io, json, os, sys
from PIL import Image, ImageDraw, ImageFilter
from playwright.sync_api import sync_playwright
MOCK = """
window.log=[];var store={};
store['history']=JSON.stringify([{u:'https://m.youtube.com/watch?v=aaaaaaaaaa1',t:'رحلة إلى جبال السودة: الطريق والضباب وأجمل الإطلالات',d:Date.now()},{u:'https://ar.wikipedia.org/wiki/درع',t:'درع - ويكيبيديا',d:Date.now()},{u:'https://m.youtube.com/watch?app=m&v=aaaaaaaaaa2',t:'تلاوة هادئة قبل النوم',d:Date.now()},{u:'https://www.aljazeera.net/news/1',t:'آخر الأخبار من المنطقة والعالم اليوم',d:Date.now()-90000000},{u:'https://youtu.be/aaaaaaaaaa3',t:'كيف تغيّر زيت المحرك بنفسك',d:Date.now()-90000000},{u:'https://x.com/',t:'X'}]);
var st={phoneFront:true,tabs:[{id:1,url:'',title:'',on:true}],url:'',title:'',site:'',progress:100,canBack:false,canForward:false,blocked:0,total:18342,shields:true,siteOn:true,desktop:false,fill:'cover',zoom:100,dark:false,keyboard:'auto',forget:false,floating:true,secret:false,listsAt:0,car:true,rail:true,night:true,theme:'auto',start:'last',app:'browser',tint:'',sleep:'0',sleepAt:0,qWifi:'auto',qData:'auto',thrift:true,noShorts:false,sponsor:true,slides:true,captions:'made',carMedia:true,deck:true,decked:false,guest:false,full:false,queue:[],soundOnly:false,hideSeen:false,noPreviews:true,hidden:[],carSound:false,carAddress:'',carName:'',offer:false,video:false,icons:1,ownKeyboard:true,version:'1.5.0'};
window.st=st;
var c=document.createElement('canvas'),g=c.getContext('2d');
function art(size,back,front){c.width=c.height=size;g.fillStyle=back;g.fillRect(0,0,size,size);g.fillStyle=front;g.beginPath();g.arc(size/2,size/2,size/4,0,7);g.fill();return c.toDataURL()}
var ICONS={'youtube.com':art(144,'#d92b2b','#fff'),'music.youtube.com':art(144,'#fff','#d92b2b'),'google.com':art(144,'#fff','#3b7de0'),'ar.wikipedia.org':art(48,'#fff','#222'),'x.com':art(144,'#111','#eee')};
c.width=360;c.height=400;g.fillStyle='#fff';g.fillRect(0,0,360,400);g.fillStyle='#889';for(var i=0;i<12;i++)g.fillRect(24,24+i*30,300-i*13,12);var SHOT=c.toDataURL();
window.App={run:function(n,a){log.push(n+' '+a);if(n==='ready')setTimeout(function(){UI.state(JSON.parse(JSON.stringify(st)))},0)},get:function(k){return store[k]||''},put:function(k,v){store[k]=v},crash:function(){return ''},diary:function(){return 'log'},paired:function(){return window.PAIRED||'[]'},icon:function(h){return ICONS[h]||''},shot:function(){return SHOT}};
"""
out = 'build/shots'; os.makedirs(out, exist_ok=True)
YT = dict(url='https://m.youtube.com/watch?v=aaaaaaaaaa1', title='رحلة إلى جبال السودة: الطريق والضباب', site='m.youtube.com', blocked=14, canBack=True, video=True,
          tabs=[{'id':1,'url':'https://m.youtube.com/watch?v=aaaaaaaaaa1','title':'رحلة إلى جبال السودة','on':True,'playing':True,'shot':1},{'id':2,'url':'https://ar.wikipedia.org/','title':'ويكيبيديا'},{'id':3,'url':'https://a.com/','title':'صفحة خاصة','secret':True}])
HOME = dict(app='youtube', url='https://m.youtube.com/', title='YouTube', site='m.youtube.com', canBack=False, tint='#0f0f0f', blocked=9, tabs=[{'id':1,'url':'https://m.youtube.com/','title':'YouTube','on':True}])
LAST = {'url':'https://m.youtube.com/watch?v=aaaaaaaaaa1','title':'رحلة إلى جبال السودة: الطريق والضباب وأجمل الإطلالات','at':754,'length':1500}
Q = [{'i':'aaaaaaaaaa1','t':'رحلة إلى جبال السودة: الطريق والضباب وأجمل الإطلالات من فوق'},{'i':'aaaaaaaaaa2','t':'تلاوة هادئة'},{'i':'aaaaaaaaaa3','t':'<b>x'}]
WATCH = dict(url='https://m.youtube.com/watch?v=aaaaaaaaaa1', title='رحلة إلى جبال السودة', video=True, decked=True, bar=False, again={'mode':'off','from':0,'to':0}, now={'playing':True,'at':754.6,'length':2012,'rate':1,'title':'رحلة إلى جبال السودة: الطريق والضباب وأجمل الإطلالات','artist':'قناة الرحلات'})
LV = {'v':'aaaaaaaaaa1','have':['hd1080','hd720','large','medium'],'now':'hd1080'}
# parts that don't depend on each other: python3 test/ui_test.py [browser|tube|sets|car], all of them when none is named
PARTS = sys.argv[1:] or ['browser', 'tube', 'sets', 'car']
def scene(n):
    top, low = [((36,52,86),(236,170,120)), ((12,16,30),(60,72,110)), ((120,130,136),(222,220,212))][n % 3]
    im = Image.new('RGB', (320, 180)); d = ImageDraw.Draw(im)
    for y in range(180): d.line((0,y,320,y), tuple(int(a+(b-a)*y/180) for a, b in zip(top, low)))
    for i in range(3): d.polygon([(0,180)] + [(x, 120 + i*18 - int(38/(i+1)*abs(((x+70*i+n*50) % 160)-80)/80)) for x in range(0,321,8)] + [(320,180)], tuple(int(c*(.55-.15*i)) for c in low))
    b = io.BytesIO(); im.filter(ImageFilter.GaussianBlur(1)).save(b, 'JPEG'); return b.getvalue()
with sync_playwright() as p:
    b = p.chromium.launch(executable_path='/usr/bin/google-chrome', args=['--no-sandbox'])
    errs = []
    def start(w, h, **k):
        pg = b.new_page(viewport={'width': w, 'height': h}, locale='ar-SA'); pg.set_default_timeout(5000); pg.on('pageerror', lambda e: errs.append(str(e)))
        pg.add_init_script(MOCK); pg.add_init_script('Object.assign(st,' + str(k).replace('True','true').replace('False','false') + ')')
        pg.route('https://i.ytimg.com/**', lambda r: r.fulfill(body=scene(int(r.request.url.split('/')[-2][-1])), content_type='image/jpeg'))
        pg.goto('file://' + os.path.abspath('assets/ui.html')); pg.wait_for_timeout(350)
        pg.evaluate("document.documentElement.style.background='#8a9'")
        return pg
    def tools(pg):
        return (lambda n: (pg.wait_for_timeout(260), pg.screenshot(path=f'{out}/{n}.png')), lambda: [x for x in pg.evaluate('log') if not x.startswith('chrome')],
                lambda **k: pg.evaluate('k=>{Object.assign(st,k);UI.state(JSON.parse(JSON.stringify(st)))}', k), lambda k: pg.locator(f'#keys [data-key="{k}"]').dispatch_event('pointerdown'),
                lambda a, arg=None: pg.click(f'[data-do="{a}"]' + (f'[data-arg="{arg}"]' if arg is not None else '') + ' >> visible=true'))
    def targets(pg, name):
        assert pg.evaluate("![...document.querySelectorAll('svg')].some(s=>/undefined/.test(s.innerHTML))"), name + ': an icon is missing'
        small = pg.evaluate("[...document.querySelectorAll('button')].filter(b=>b.offsetParent&&!b.closest('#keys')&&(b.offsetHeight<44||b.offsetWidth<44)).map(b=>b.dataset.do||b.id)")
        over = pg.evaluate("[...document.querySelectorAll('#nav,#sheet,#body,#field')].filter(e=>e.offsetParent!==null||getComputedStyle(e).position==='fixed').filter(e=>!e.hidden&&e.scrollWidth>e.clientWidth+1).map(e=>e.id)")
        assert not small and not over, (name, small, over)
    if 'browser' in PARTS:
        # ------------------------------------------------ car
        pg = start(800, 480); shot, log, setst, key, do = tools(pg)
        assert 'layout full:rail' in log(); shot('car_home'); targets(pg, 'car home')
        do('search'); assert pg.is_hidden('#nav')
        for c in 'سورة': key(c)
        key(' '); key('ا'); key('ل'); key('ERASE'); shot('car_search'); assert pg.inner_text('#typed') == 'سورة ا', repr(pg.inner_text('#typed'))
        key('ENTER'); assert any(x.startswith('go https://www.google.com/search?q=%D8%B3') for x in log()), log()
        setst(**YT); assert log()[-1] == 'layout rail', log()[-3:]; shot('car_page'); setst(progress=40); shot('car_loading'); setst(progress=100)
        do('toggleShield'); shot('car_shield'); targets(pg, 'shield'); do('site'); assert log()[-1] == 'site false'
        do('toggleTabs'); assert 'snap ' in log()[-3:]; shot('car_tabs'); targets(pg, 'tabs'); do('close', 2); assert log()[-1] == 'close 2'
        do('toggleMenu'); shot('car_menu'); targets(pg, 'menu'); assert pg.evaluate('sheet.scrollHeight<=sheet.clientHeight+1'), 'car menu scrolls'
        assert pg.evaluate("[...document.querySelectorAll('#sheet .row .t')].every(e=>e.scrollWidth<=e.clientWidth+1&&e.offsetHeight<30)"), 'car menu wraps'
        do('panel', 'settings'); assert pg.locator('[data-do=carFront]').count() == 0; shot('car_settings'); targets(pg, 'settings'); do('choose', 'fill'); shot('car_choose'); targets(pg, 'choose'); do('fill', 'contain'); assert log()[-1] == 'set fill=contain'; assert pg.evaluate('UI.back()') is True; do('choose', 'theme'); do('theme', 'light'); assert log()[-1] == 'set theme=light'; pg.click('.hop')
        do('clear'); assert 'clear ' not in log(); do('clear'); assert 'clear ' in log()
        assert pg.evaluate('UI.back()') is True and pg.evaluate('UI.back()') is False
        do('search'); assert pg.inner_text('.chips .on') == 'YouTube'; key('LANG')
        for c in ['x', '.com']: key(c)
        key('ENTER'); assert 'go https://x.com' in log()[-3:], log()[-3:]
        pg.evaluate("UI.field('text')"); assert log()[-1] == 'layout keys:232'; pg.set_viewport_size({'width':800,'height':232}); shot('car_keys')
        n = len(log()); key('a'); assert log()[n] == 'page type:a'; key('ENTER'); assert log()[-1] == 'page enter:'; pg.evaluate("UI.field('')"); assert log()[-1] == 'layout rail'
        pg.set_viewport_size({'width':800,'height':480}); do('toggleMenu'); do('collapse'); assert log()[-1] == 'layout mini'; pg.set_viewport_size({'width':56,'height':56}); shot('mini'); pg.click('#mini'); assert log()[-1] == 'layout rail'
        pg.set_viewport_size({'width':800,'height':480}); do('toggleMenu'); do('find'); assert log()[-1] == 'layout full:rail', log()[-3:]
        for c in 'ab': key(c)
        key('ENTER'); assert log()[-2:] == ['find ab', 'layout rail'], log()[-3:]
        pg.evaluate('UI.found(1,3)'); shot('car_find'); do('findNext'); assert log()[-1] == 'findNext true'; do('leave'); assert log()[-1] == 'findEnd ', log()[-2:]
        pg.evaluate("UI.link('https://a.com/x?y=1','https://a.com/i.png')"); shot('car_link'); do('openPrivate'); assert 'private https://a.com/x?y=1' in log()[-2:]
        pg.evaluate("UI.ask('meet.com','camera+mic')"); shot('car_ask'); do('answer', 'true'); assert 'answer true' in log()[-2:]
        pg.evaluate("UI.ask('meet.com','mic')"); pg.evaluate('UI.back()'); assert len([x for x in log() if x.startswith('answer')]) == 2
        # a button that didn't change keeps its element while the page reports progress, so a press isn't lost
        pg.evaluate("window.keep=document.querySelector('[data-do=toggleMenu]')"); setst(total=99999); assert pg.evaluate("keep.isConnected")
        # ------------------------------------------------ phone
        pg = start(400, 830, car=False, rail=False, night=False, ownKeyboard=False); shot, log, setst, key, do = tools(pg)
        shot('phone_home'); targets(pg, 'phone home'); do('edit'); shot('phone_edit'); do('untile', 5); assert pg.locator('.site').count() == 5; do('edit')
        do('search'); assert pg.evaluate("document.activeElement.id") == 'real'; pg.keyboard.type('درع'); shot('phone_search'); pg.keyboard.press('Enter'); assert any('go https://www.google.com' in x for x in log()[-3:])
        setst(**YT); shot('phone_page'); targets(pg, 'phone page'); do('pip'); assert log()[-1] == 'pip '; setst(video=False); do('reload'); assert log()[-1] == 'reload '; setst(progress=30); do('stop'); assert log()[-1] == 'stop '; setst(progress=100, video=True)
        do('toggleMenu'); shot('phone_menu'); targets(pg, 'phone menu'); do('fav'); assert pg.evaluate("JSON.parse(App.get('tiles')).length") == 6
        do('find'); pg.keyboard.type('سلام'); assert log()[-1] == 'find سلام' and 'layout dock' in log(), log()[-6:]; pg.evaluate('UI.found(2,9)'); shot('phone_find'); pg.click('#leave'); assert 'findEnd ' in log()
        do('toggleTabs'); shot('phone_tabs'); targets(pg, 'phone tabs'); do('select', 2); assert 'select 2' in log()[-2:]
        do('toggleMenu'); do('panel', 'history'); shot('phone_history'); targets(pg, 'history'); n = pg.locator('#body .row').count(); pg.click('[data-do=unvisit] >> nth=0'); assert pg.locator('#body .row').count() == n - 1; pg.evaluate('UI.back()')
        do('toggleMenu'); do('panel', 'settings'); shot('phone_settings'); targets(pg, 'phone settings'); do('choose', 'start'); do('start', 'home'); assert log()[-1] == 'set start=home'; do('start', 'https://m.youtube.com/'); assert log()[-1] == 'set start=https://m.youtube.com/', log()[-1]; setst(start='https://m.youtube.com/'); shot('phone_start'); targets(pg, 'start')
        assert pg.locator('[role=radio][aria-checked=true]').count() == 1 and pg.locator('[role=radio]').count() == 8, pg.locator('[role=radio]').count(); do('start', 'https://x.com/'); assert log()[-1] == 'set start=https://x.com/'; setst(start='https://gone.com/a?b=1'); assert 'gone.com' in pg.inner_text('[role=radio][aria-checked=true]'); pg.evaluate('UI.back()'); assert 'gone.com' in pg.inner_text('[data-arg=start]'); setst(start='last'); do('copyDiary'); assert 'copy log' in log()[-2:]; do('floating'); assert log()[-1] == 'set floating=false'; pg.evaluate('UI.back()')
        do('toggleShield'); shot('phone_shield'); pg.evaluate('UI.back()')
        do('toggleMenu'); do('translate'); assert any('go https://translate.google.com/translate?sl=auto&tl=ar&u=https%3A' in x for x in log()[-3:])
        before = pg.evaluate("JSON.parse(App.get('history')).length"); setst(url='https://secret.com/', title='s', secret=True); assert pg.evaluate("JSON.parse(App.get('history')).length") == before
        setst(url='', title='', site='', canBack=False, tabs=[{'id':1,'url':'','title':'','on':True,'secret':True}]); shot('phone_private')
        setst(secret=False, night=True, tabs=[{'id':1,'url':'','title':'','on':True}]); shot('phone_home_dark')
        # YouTube's own ground, and grey has no tint
        v = lambda n: pg.evaluate("n=>getComputedStyle(document.body).getPropertyValue('--'+n).trim()", n)
        assert v('ground') == '#0f0f0f' and all(v(n)[1:3] == v(n)[3:5] == v(n)[5:7] for n in ['raise', 'press', 'line', 'text', 'soft', 'sheet', 'card'])
        assert any(x.startswith('icons ["https://www.instagram.com/"') for x in log()), 'asks once for what is missing'; assert len([x for x in log() if x.startswith('icons')]) == 1
        setst(**YT); shot('dark_page'); do('toggleMenu'); shot('dark_menu'); pg.evaluate('UI.back()'); do('toggleShield'); shot('dark_shield'); pg.evaluate('UI.back()'); do('toggleTabs'); shot('dark_tabs'); pg.evaluate('UI.back()'); do('toggleMenu'); do('panel', 'settings'); shot('dark_settings'); do('panel', 'history') if False else pg.evaluate('UI.back()'); do('toggleMenu')
        # pulled down, the sheet goes
        pg.evaluate("var s=document.getElementById('sheet'),t=(n,y)=>s.dispatchEvent(new TouchEvent(n,{bubbles:true,touches:n==='touchend'?[]:[new Touch({identifier:1,target:s,clientX:100,clientY:y})]}));t('touchstart',300);t('touchmove',360);t('touchend')"); assert pg.is_visible('#sheet')
        pg.evaluate("t('touchstart',300);t('touchmove',420);t('touchend')"); assert pg.is_hidden('#sheet')
        pg = start(360, 640, car=False, rail=False, night=False, ownKeyboard=False, theme='dark'); shot, log, setst, key, do = tools(pg); shot('phone_small'); setst(**YT); do('toggleMenu'); targets(pg, 'small menu')
        do('app', 'youtube'); assert log()[-1] == 'set app=youtube', log()[-2:]
    if 'tube' in PARTS:
        # ------------------------------------------------ YouTube as an app
        pg = start(400, 830, car=False, rail=False, ownKeyboard=False, app='youtube'); shot, log, setst, key, do = tools(pg); back = lambda: pg.evaluate('UI.back()'); more = lambda: pg.evaluate("UI.deck('more')")
        assert log()[-1] == 'layout dock' and pg.is_hidden('#body'), log()[-3:]   # nothing of the browser's home page before YouTube is there
        setst(**HOME); shot('tube_home'); targets(pg, 'tube home'); assert pg.locator('#nav button').count() == 4 and pg.locator('#nav .on').inner_text() == 'الرئيسية'
        assert pg.evaluate("getComputedStyle(document.getElementById('nav')).backgroundColor") == 'rgb(15, 15, 15)' and [x for x in pg.evaluate('log') if x.startswith('chrome')][-1] == 'chrome #0f0f0f dark'
        setst(tint='#ffffff'); assert [x for x in pg.evaluate('log') if x.startswith('chrome')][-1] == 'chrome #ffffff light'; shot('tube_light'); setst(tint='#0f0f0f')
        do('place', '/feed/subscriptions'); assert log()[-1] == 'tubeGo /feed/subscriptions'; setst(url='https://m.youtube.com/feed/subscriptions', canBack=True); assert pg.locator('#nav .on').inner_text() == 'الاشتراكات'
        setst(url='https://m.youtube.com/shorts/abc'); assert pg.locator('#nav .on').inner_text() == 'Shorts'; setst(url='https://m.youtube.com/feed/you'); assert pg.locator('#nav .on').inner_text() == 'أنت'
        # "You": what was watched, the lists; and home again without loading it anew
        setst(url='https://m.youtube.com/'); do('me'); shot('tube_me'); targets(pg, 'me'); assert log()[-1] == 'layout full:dock' and pg.locator('#nav .on').inner_text() == 'أنت' and pg.locator('.mine .film').count() == 2
        n = len([x for x in log() if x.startswith('tubeGo')]); do('place', '/'); assert pg.is_hidden('#body') and len([x for x in log() if x.startswith('tubeGo')]) == n and log()[-1] == 'layout dock'
        do('me'); do('over', '/playlist?list=WL'); assert 'over /playlist?list=WL' in log()[-2:] and pg.is_hidden('#body'); do('me'); pg.click('.mine .film >> nth=1'); assert any('aaaaaaaaaa2' in x for x in log()[-2:]) and pg.is_hidden('#body'), log()[-2:]
        # not signed in: the lists of an account aren't offered, signing in is
        setst(guest=True); do('me'); shot('tube_me_guest'); targets(pg, 'guest'); assert 'تسجيل الدخول' in pg.inner_text('#body') and pg.locator('[data-do=over]').count() == 0; pg.click('#body [data-do=place]'); assert 'tubeGo /feed/library' in log()[-2:]; setst(guest=False)
        # a video has the screen to itself; what a long press opens lies over it, and leaves it alone afterwards
        setst(**WATCH); assert log()[-1] == 'layout bare' and pg.is_hidden('#nav'), log()[-2:]
        pg.evaluate("UI.link('https://m.youtube.com/watch?v=aaaaaaaaaa2','')"); assert log()[-1] == 'layout full:bare'; shot('tube_link'); assert pg.locator('[data-do=openTab]').count() == 0; do('copyText'); assert 'layout bare' in log()[-3:], log()[-4:]
        setst(bar=True); assert log()[-1] == 'layout over' and pg.is_visible('#nav') and pg.locator('#nav .on').count() == 0 and pg.locator('#nav button').count() == 4; shot('tube_over'); more(); assert log()[-1] == 'layout full:over'
        setst(bar=False); assert log()[-1] == 'layout full:over' and pg.is_visible('#nav'); back(); assert log()[-1] == 'layout bare', log()[-2:]
        # where YouTube's own buttons are over the video, the bar has the menu
        setst(bar=True, decked=False); assert pg.locator('#nav button').count() == 5; targets(pg, 'five'); pg.click('#nav [data-arg=more]'); assert pg.is_visible('#sheet [data-do=voiceOnly], #sheet [data-arg=model]'); back(); setst(bar=False, decked=True)
        # the gear over a video: short lists, each with a way back, as on YouTube
        setst(levels=LV, qFor='qWifi'); more(); shot('tube_more'); targets(pg, 'video menu'); assert [pg.locator(f'#sheet [data-arg={x}]').count() for x in ['quality', 'caps', 'speed', 'sleepy', 'again', 'settings']] == [1] * 6 and '1080p' in pg.inner_text('[data-arg=quality]') and 'عادية' in pg.inner_text('[data-arg=speed]')
        do('panel', 'speed'); shot('tube_speed'); targets(pg, 'speed'); assert pg.locator('[role=radio]').count() == 8 and pg.inner_text('[aria-checked=true]') == 'عادية'; do('back'); assert pg.is_visible('[data-arg=speed]'); do('panel', 'speed'); assert back() is True and pg.is_visible('[data-arg=speed]')
        do('panel', 'speed'); do('speed', '1.5'); assert 'speed 1.5' in log()[-3:] and pg.is_hidden('#sheet'), log()[-3:]; more(); assert '1.5x' in pg.inner_text('[data-arg=speed]')
        do('panel', 'sleepy'); shot('tube_sleep'); targets(pg, 'sleep'); do('sleep', '30'); assert 'sleep 30' in log()[-3:] and pg.is_hidden('#sheet'), log()[-3:]; pg.evaluate("Object.assign(st,{sleep:'30',sleepAt:Date.now()+29.5*60000});UI.state(JSON.parse(JSON.stringify(st)))"); more(); assert 'باقي 30 د' in pg.inner_text('[data-arg=sleepy]'); setst(sleep='0', sleepAt=0)
        do('panel', 'caps'); shot('tube_caps'); targets(pg, 'caps'); do('capsTo', 'any'); assert 'set captions=any' in log()[-3:] and pg.is_hidden('#sheet'), log()[-3:]
        more(); do('panel', 'quality'); shot('tube_quality_now'); targets(pg, 'quality now'); assert pg.locator('[role=radio]').count() == 5 and pg.locator('.levels').count() == 0; do('qualityTo', 'hd720'); assert 'set qWifi=hd720' in log()[-3:] and pg.is_hidden('#sheet'), log()[-3:]
        # the buttons over the video open the same lists, at once, and a full screen has them too
        setst(full=True); assert log()[-1] == 'layout bare'; pg.evaluate("UI.deck('quality')"); assert log()[-1] == 'layout full:bare' and pg.locator('[data-do=back] >> visible=true').count() == 0; back(); assert log()[-1] == 'layout bare' and pg.is_hidden('#sheet'); setst(full=False, levels=None); pg.evaluate("UI.deck('quality')"); assert 'بعد أن يبدأ' in pg.inner_text('#sheet'); back()
        more(); do('hideThis'); assert any(x.startswith('set hidden=[') and 'قناة الرحلات' in x for x in log()[-4:]), log()[-4:]; more(); do('pip'); assert 'pip ' in log()[-3:]
        # another video closes what was about the last one
        more(); do('panel', 'speed'); setst(url='https://m.youtube.com/watch?v=aaaaaaaaaa2'); assert pg.is_hidden('#sheet'); setst(**WATCH)
        # repeating
        more(); do('panel', 'again'); shot('tube_again_off'); targets(pg, 'again off'); do('again', 'part'); assert log()[-1] == 'again part'
        setst(again={'mode':'part','from':65.3,'to':3725}); shot('tube_again'); targets(pg, 'again'); assert '1:05' in pg.inner_text('#sheet') and '1:02:05' in pg.inner_text('#sheet'); do('again', 'to'); assert log()[-1] == 'again to'; do('again', 'from-1'); assert log()[-1] == 'again from-1'; back(); assert '1:05' in pg.inner_text('[data-arg=again]') and 'تكرار' in pg.inner_text('[data-arg=again]'); back(); assert pg.is_hidden('#sheet')
        # Shorts gone, and asking aloud in their place
        setst(**HOME, now=None, again=None, video=False, noShorts=True); shot('tube_noshorts'); assert 'Shorts' not in pg.inner_text('#nav') and pg.locator('#nav button').count() == 4; targets(pg, 'no shorts'); pg.click('#nav [data-do=voice]'); assert log()[-1] == 'voice ar-SA' and pg.locator('#nav .on').inner_text() == 'بحث صوتي'; back()
        do('me'); do('search'); assert pg.is_visible('#mic') and pg.get_attribute('#real', 'placeholder') == 'ابحث في يوتيوب'; shot('tube_search'); targets(pg, 'tube search'); assert pg.evaluate("document.getElementById('field').getBoundingClientRect().top") == 0; pg.keyboard.type('a'); assert pg.is_hidden('#mic'); back(); back()
        do('me'); do('search'); pg.click('#mic'); assert log()[-1] == 'voice ar-SA', log()[-2:]; shot('voice'); targets(pg, 'voice'); pg.evaluate("UI.heard('part','سورة')"); assert 'سورة' in pg.inner_text('#sheet'); do('tongue', 'en-US'); assert log()[-1] == 'voice en-US'
        pg.evaluate("UI.heard('nothing','')"); shot('voice_nothing'); do('voice'); pg.evaluate("UI.heard('done','سورة الكهف')"); assert any(x.startswith('go https://m.youtube.com/results?search_query=%D8%B3') for x in log()[-3:]) and pg.is_hidden('#sheet') and 'voiceStop ' not in log()[-3:], log()[-4:]
        pg.evaluate('UI.voice()'); assert pg.is_visible('.voice') and log()[-1].startswith('voice '); back(); assert 'voiceStop ' in log()[-2:] and pg.is_hidden('#sheet'), log()[-2:]; n = len(log()); pg.evaluate("UI.heard('done','x')"); assert len(log()) == n; setst(noShorts=False)
        # the last video, offered above the bar: taken, refused, and only on the front page
        setst(bar=False, url='https://m.youtube.com/', last=LAST, offer=True); assert log()[-1] == 'layout card', log()[-2:]; pg.wait_for_timeout(300); shot('tube_offer'); targets(pg, 'offer'); assert pg.evaluate("[offer.getBoundingClientRect().bottom,nav.getBoundingClientRect().top]") == [770, 770] and 'باقي 12 د' in pg.inner_text('#offer')
        pull = lambda x, y: pg.evaluate("([x,y])=>{var o=document.getElementById('offer'),t=(n,a,b)=>o.dispatchEvent(new TouchEvent(n,{bubbles:true,touches:n==='touchend'?[]:[new Touch({identifier:1,target:o,clientX:a,clientY:b})]}));t('touchstart',200,700);t('touchmove',200+x,700+y);t('touchend')}", [x, y])
        n = len(log()); pull(30, 5); assert len(log()) == n and pg.is_visible('#offer') and pg.evaluate("offer.style.transform") == ''; pull(140, 5); assert log()[-1] == 'noOffer ' and pg.is_hidden('#offer'); setst(offer=False); setst(offer=True); assert pg.is_visible('#offer') and pg.evaluate("offer.style.transform") == ''; pull(3, 60); assert log()[-1] == 'noOffer '; pg.wait_for_timeout(350); setst(offer=False); setst(offer=True)
        pg.set_viewport_size({'width':400,'height':156}); shot('tube_offer_real'); pg.set_viewport_size({'width':400,'height':830})
        setst(url='https://m.youtube.com/feed/subscriptions'); assert log()[-1] == 'layout dock' and pg.is_hidden('#offer'); setst(url='https://m.youtube.com/'); do('noOffer'); assert log()[-1] == 'noOffer '; do('goOn'); assert log()[-1] == 'goOn '
        do('me'); assert pg.is_hidden('#offer'); back(); setst(offer=False); assert log()[-1] == 'layout dock'
        # sharing: the app's own sheet, with a short address that follows the choice of where it begins
        pg.evaluate("var c=document.createElement('canvas'),g=c.getContext('2d');var a=(b,f)=>{c.width=c.height=132;g.clearRect(0,0,132,132);g.fillStyle=b;g.beginPath();g.arc(66,66,66,0,7);g.fill();g.fillStyle=f;g.beginPath();g.arc(66,66,26,0,7);g.fill();return c.toDataURL()};window.TO=[['واتساب','#25d366'],['تيليجرام','#2aabee'],['سناب شات','#fffc00','#222'],['الرسائل','#1a73e8'],['Instagram','#d6337c'],['X','#111'],['Gmail','#f1f1f1','#d93025']].map((x,i)=>({c:'a.b'+i+/C/.source,n:x[0],p:a(x[1],x[2]||'#fff')}))")
        keep = pg.evaluate('JSON.parse(JSON.stringify(st))'); setst(url='https://m.youtube.com/watch?v=aaaaaaaaaa1&pp=zz', bar=False, now={'playing':True,'at':754.6,'length':2012,'title':'رحلة إلى جبال السودة: الطريق والضباب وأجمل الإطلالات','artist':'قناة الرحلات'}, again={'mode':'off','from':0,'to':0})
        pg.evaluate("UI.share('https://m.youtube.com/watch?v=aaaaaaaaaa1&pp=zz','')"); assert 'targets ' in log()[-3:], log()[-3:]; shot('share_wait'); pg.evaluate('UI.targets(TO)'); shot('share'); targets(pg, 'share')
        assert pg.inner_text('.address .cut') == 'youtu.be/aaaaaaaaaa1' and 'قناة الرحلات' in pg.inner_text('.about') and pg.locator('.apps button').count() == 8
        do('shareFrom'); shot('share_from'); assert pg.inner_text('.address .cut') == 'youtu.be/aaaaaaaaaa1?t=754'; do('copyShare'); assert log()[-1] == 'copy https://youtu.be/aaaaaaaaaa1?t=754' and pg.is_visible('.address .done'); shot('share_copied')
        pg.click('.apps button >> nth=1'); sent = json.loads([x for x in log() if x.startswith('share ')][-1][6:]); assert sent['c'] == 'a.b1C' and sent['u'].endswith('?t=754') and sent['t'].startswith('رحلة') and pg.is_hidden('#sheet'), sent
        for u, short in [('https://m.youtube.com/shorts/aaaaaaaaaa3?si=1', 'youtube.com/shorts/aaaaaaaaaa3'), ('https://youtu.be/aaaaaaaaaa3?si=qq', 'youtu.be/aaaaaaaaaa3'), ('https://m.youtube.com/playlist?list=PL1&si=2', 'youtube.com/playlist?list=PL1'), ('https://www.youtube.com/@x?si=3', 'youtube.com/@x'), ('https://a.com/?si=3', 'a.com/?si=3')]:
            pg.evaluate("u=>UI.share(u,'عنوان <b>')", u); assert pg.inner_text('.address .cut') == short and pg.locator('[data-do=shareFrom]').count() == 0 and pg.locator('.about b b').count() == 0, short; pg.evaluate('UI.back()')
        more(); do('share'); assert pg.is_visible('.apps'); pg.evaluate('UI.back()')
        pg.evaluate("UI.link('https://m.youtube.com/watch?v=aaaaaaaaaa2&pp=x','',{n:'قناة',h:'@x',t:'تلاوة'})"); do('shareText'); assert pg.inner_text('.about') .split() == ['تلاوة','قناة'] and pg.inner_text('.address .cut') == 'youtu.be/aaaaaaaaaa2'; pg.click('.apps button >> nth=7'); assert json.loads([x for x in log() if x.startswith('share ')][-1][6:])['c'] == ''
        setst(theme='light', night=False, tint='#ffffff'); pg.evaluate("UI.share('https://m.youtube.com/watch?v=aaaaaaaaaa1','')"); shot('share_light'); pg.evaluate('UI.back()'); pg.evaluate('k=>{Object.keys(st).forEach(x=>delete st[x]);Object.assign(st,k);UI.state(JSON.parse(JSON.stringify(st)))}', keep)
        pg.evaluate("UI.link('https://m.youtube.com/watch?v=aaaaaaaaaa2&pp=x','',{n:'قناة',h:'@x',t:'تلاوة \"هادئة\"'})"); shot('tube_link_queue'); targets(pg, 'link queue'); do('queueFirst'); assert 'queueFirst {"i":"aaaaaaaaaa2","t":"تلاوة \\"هادئة\\""}' in log()[-2:], log()[-2:]
        pg.evaluate("UI.link('https://m.youtube.com/watch?v=aaaaaaaaaa3','',{n:'',h:'',t:'x'})"); assert pg.locator('[data-do=hideChannel]').count() == 0; do('queueLast'); assert any(x.startswith('queueLast {"i":"aaaaaaaaaa3"') for x in log()[-2:]); pg.evaluate("UI.link('https://m.youtube.com/playlist?list=1','',null)"); assert pg.locator('[data-do=queueFirst]').count() == 0; pg.evaluate('UI.back()')
        # up next: from a long press, first or last, and then in another order; taken back too
        do('me'); do('panel', 'queue'); assert pg.locator('#body [data-do=unqueue]').count() == 0; assert back() is True and pg.is_visible('.mine'); setst(queue=Q); assert '3' in pg.inner_text('[data-arg=queue]'); do('panel', 'queue'); shot('tube_queue'); targets(pg, 'queue')
        pg.click('[data-do=sooner] >> nth=1'); assert log()[-1].startswith('queueSet [{"i":"aaaaaaaaaa1"') and log()[-1].index('aaa3') < log()[-1].index('aaa2'), log()[-1]; pg.click('[data-do=unqueue] >> nth=0'); assert 'aaa1' not in log()[-1] and 'aaa2' in log()[-1]
        setst(queue=Q); do('unqueue', 1); u = [x for x in log() if x.startswith('undo ')][-1]; assert 'حُذف من الدور' in u and log()[-1].startswith('queueSet'); pg.evaluate("n=>UI.undo(n)", int(u.split()[1])); assert json.loads(log()[-1][9:]) == Q; n = len(log()); pg.evaluate("n=>UI.undo(n)", int(u.split()[1])); assert len(log()) == n
        do('queueClear'); u = [x for x in log() if x.startswith('undo ')][-1]; pg.evaluate("n=>UI.undo(n)", int(u.split()[1])); assert json.loads(log()[-1][9:]) == Q; setst(queue=Q); do('me'); do('panel', 'queue'); do('queuePlay', 'aaaaaaaaaa2'); assert 'queuePlay aaaaaaaaaa2' in log()[-2:] and pg.is_hidden('#body'); setst(queue=[], hidden=[])
        # no music: from its button over the video
        setst(**WATCH); pg.evaluate("UI.deck('model')"); shot('tube_model'); assert '42' in pg.inner_text('#sheet') and '{n}' not in pg.inner_text('#sheet'); setst(modelSize=7); assert '7 ميجا' in pg.inner_text('#sheet'); targets(pg, 'model'); pg.click('[data-do=voiceModel]'); assert log()[-1] == 'voiceModel get'; setst(model='load', modelAt=37); assert '37%' in pg.inner_text('#sheet'); shot('tube_model_load'); do('voiceModel', 'stop'); assert log()[-1] == 'voiceModel stop'; setst(model='open', modelAt=80); assert 'التجهيز' in pg.inner_text('#sheet'); setst(model='failed'); assert 'توقف' in pg.inner_text('#sheet'); shot('tube_model_failed'); setst(model='full'); assert 'مساحة' in pg.inner_text('#sheet'); setst(model='ready', strong='none'); shot('tube_model_ready'); targets(pg, 'strong'); do('voiceModel', 'getStrong'); assert log()[-1] == 'voiceModel getStrong'; setst(strong='load', strongAt=44); assert '44%' in pg.inner_text('#sheet'); setst(strong='ready', strongOn=True); shot('tube_model_strong'); do('voiceStrong', 'false'); assert log()[-1] == 'voiceStrong false'; n = len(log()); do('voiceDrop', 'removeStrong'); assert len(log()) == n and 'مرة أخرى للحذف' in pg.inner_text('#sheet'); do('voiceDrop', 'removeStrong'); assert log()[-1] == 'voiceModel removeStrong'; setst(strong='none', modelUses=59); shot('tube_model_drop'); targets(pg, 'drop'); do('voiceDrop', 'remove'); do('voiceDrop', 'remove'); assert log()[-1] == 'voiceModel remove'; pg.evaluate('UI.back()')
        if pg.is_visible('#sheet'): back()
        setst(decked=False, model='ready'); more(); do('voiceOnly'); assert 'voiceOnly true' in log()[-2:] and pg.is_hidden('#sheet'); setst(voiceOnly=True); more(); assert pg.get_attribute('[data-do=voiceOnly]', 'aria-checked') == 'true'; do('soundOnly'); setst(voiceOnly=False); assert 'soundOnly true' in log()[-2:], log()[-2:]; back(); setst(soundOnly=False, decked=True)
    if 'sets' in PARTS:
        # ------------------------------------------------ YouTube as an app: the settings, and what is changed there
        from urllib.parse import unquote
        pg = start(400, 830, car=False, rail=False, ownKeyboard=False, app='youtube'); shot, log, setst, key, do = tools(pg); back = lambda: pg.evaluate('UI.back()'); more = lambda: pg.evaluate("UI.deck('more')"); setst(**HOME)
        def sets(page=None):
            while pg.is_visible('#body') or pg.is_visible('#sheet'): back()
            do('me'); do('panel', 'settings')
            if page: do('panel', page)
        ALL = ['sQuality', 'sPlayer', 'sMusic', 'sLists', 'sLooks', 'setCar', 'sSafety', 'sHelp']
        sets(); shot('tube_settings'); targets(pg, 'settings'); assert [x.get_attribute('data-arg') for x in pg.locator('#cats .row').all()] == ALL and pg.evaluate('body.scrollHeight<=body.clientHeight+1')
        for x in ALL: do('panel', x); shot('set_' + x); targets(pg, x); do('back'); assert pg.is_visible('#seek'), x
        assert back() is True and pg.is_visible('.mine') and back() is True and pg.is_hidden('#body')
        # looking for a setting: found by any of its words, however they are spelt, and changed right there
        sets(); pg.click('#seek'); pg.keyboard.type('الاعلانات'); shot('tube_find_setting'); targets(pg, 'found settings'); assert pg.is_hidden('#cats') and pg.locator('#hits [data-do=sponsor]').count() == 1 and pg.locator('#hits [data-do=shields]').count() == 1; pg.click('#hits [data-do=sponsor]'); assert log()[-1] == 'set sponsor=false'; setst(sponsor=False); assert pg.input_value('#seek') == 'الاعلانات' and pg.is_visible('#hits') and pg.get_attribute('#hits [data-do=sponsor]', 'aria-checked') == 'false'
        pg.fill('#seek', 'قققق'); assert 'لا توجد نتيجة' in pg.inner_text('#hits'); pg.fill('#seek', ''); assert pg.is_visible('#cats') and pg.is_hidden('#hits')
        # short choices are all in sight; one set elsewhere to something else shows too
        sets('sQuality'); do('qData', 'hd720'); assert log()[-1] == 'set qData=hd720'; setst(qData='large'); assert pg.inner_text('.segs [data-do=qData].on') == '480p'; targets(pg, 'six'); do('thrift'); assert log()[-1] == 'set thrift=false'; back(); assert '480p' in pg.inner_text('[data-arg=sQuality]')
        sets('sLooks'); do('theme', 'light'); assert log()[-1] == 'set theme=light'; do('zoom', '120'); assert any('120' in x for x in log()[-2:]); do('keyboard', 'off') if pg.locator('[data-do=keyboard][data-arg=off]').count() else None; do('choose', 'app'); shot('tube_choose'); targets(pg, 'choose'); back(); assert pg.is_visible('[data-do=zoom] >> nth=0'); setst(theme='auto', zoom=100)
        sets('sPlayer'); do('deck'); assert log()[-1] == 'set deck=false'; do('slides'); assert log()[-1] == 'set slides=false'; do('fill', 'contain'); assert log()[-1] == 'set fill=contain'; do('floating'); assert log()[-1] == 'set floating=false'; do('choose', 'captions'); shot('tube_captions'); targets(pg, 'captions'); do('captions', 'any'); assert log()[-1] == 'set captions=any'; back(); assert pg.is_visible('[data-do=deck]'); do('phoneSound'); assert 'phoneSound ' in log()[-3:]
        # the same without music: the title without its trimmings, and the words that such versions carry
        for t, e in [('#جوبي عراقي 2021 || روحي نخله بتكريت الفنان شرحبيل التعمري', 'عراقي روحي نخله بتكريت الفنان شرحبيل التعمري'), ('مشاعل - صوب الرياض (حصرياً) | 2021', 'مشاعل صوب الرياض'), ('Artist - Song Name [Official Music Video] 4K 🎵', 'Artist Song Name'), ('2021', '2021')]:
            setst(**dict(WATCH, title=t + ' - YouTube', now=None)); more(); do('plainHere'); assert pg.inner_text('#sheet h2') == e, (e, pg.inner_text('#sheet h2')); back()
            while pg.is_visible('#sheet'): back()
        setst(title='مشاعل - صوب الرياض (حصرياً) | 2021'); more(); do('plainHere'); shot('tube_plain'); targets(pg, 'plain'); do('plainFind', 'beat'); assert unquote(log()[-1]).endswith('search_query=مشاعل صوب الرياض بدون ايقاع') and pg.is_hidden('#sheet'), log()[-1]
        pg.evaluate("UI.link('https://m.youtube.com/watch?v=aaaaaaaaaa2','',{n:'ق',h:'@x',t:'شيلة الليل'})"); do('plainLink'); do('plainFind', 'music'); assert unquote(log()[-1]).endswith('=شيلة الليل بدون موسيقى'); setst(**HOME, again=None, video=False)
        say = lambda t: (pg.evaluate('UI.voice()'), pg.evaluate("t=>UI.heard('done',t)", t), unquote([x for x in log() if x.startswith('go ')][-1]))[2]
        sets('sMusic'); do('choose', 'plain'); shot('tube_plain_all'); targets(pg, 'plain all'); do('plain', 'beat'); assert log()[-1] == 'set plain=beat'; setst(plain='beat'); back(); assert 'بدون إيقاع' in pg.inner_text('[data-arg=plain]'); back(); back(); back(); assert say('شيلة').endswith('=شيلة بدون ايقاع') and say('نشيد بدون موسيقى').endswith('=نشيد بدون موسيقى'); setst(plain='off')
        # what is left out: a word typed, a channel from a long press, and both taken back
        sets('sLists'); do('noShorts'); assert log()[-1] == 'set noShorts=true'; do('hideSeen'); assert log()[-1] == 'set hideSeen=true'; do('noPreviews'); assert log()[-1] == 'set noPreviews=false'; do('phoneFront'); assert log()[-1].startswith('set phoneFront='); do('panel', 'hidden'); shot('tube_hidden_none'); n = len(log()); do('addWord'); assert len(log()) == n
        pg.fill('#word', ' كرة '); pg.keyboard.press('Enter'); assert log()[-1] == 'set hidden=[{"k":"word","n":"كرة"}]', log()[-1]; setst(hidden=[{'k':'word','n':'كرة'},{'k':'channel','n':'قناة <b>','h':'/@x'}]); pg.fill('#word', 'كرة'); do('addWord'); assert len([x for x in log() if x.startswith('set hidden')]) == 1
        pg.fill('#word', 'نص'); setst(total=5); assert pg.input_value('#word') == 'نص'; shot('tube_hidden'); targets(pg, 'hidden'); do('unhide', 0); assert log()[-1] == 'set hidden=[{"k":"channel","n":"قناة <b>","h":"/@x"}]'; back(); assert pg.is_visible('[data-arg=hidden]') and '2' in pg.inner_text('[data-arg=hidden]')
        # the car's Bluetooth
        sets('setCar'); do('qCar', 'hd1080'); assert log()[-1] == 'set qCar=hd1080'; do('carMedia'); assert log()[-1] == 'set carMedia=false'
        assert pg.locator('[data-arg=car]').count() == 0; do('carSound'); assert log()[-1] == 'carSound true'; setst(carSound=True); pg.evaluate('UI.pickCar()'); assert 'لا توجد' in pg.inner_text('#body'); pg.evaluate("window.PAIRED=JSON.stringify([{a:'AA:BB:CC:DD:EE:FF',n:'Honda HFT',car:true},{a:'11:22:33:44:55:66',n:\"Reslan's soundcore\",car:false}]);UI.pickCar()"); shot('tube_car_pick'); targets(pg, 'car pick'); pg.click('[data-do=car] >> nth=0'); assert log()[-1] == 'car AA:BB:CC:DD:EE:FF=Honda HFT', log()[-1]
        setst(carAddress='AA:BB:CC:DD:EE:FF', carName='Honda HFT'); assert pg.locator('[role=radio][aria-checked=true]').count() == 1; back(); assert 'Honda HFT' in pg.inner_text('[data-arg=car]'); shot('tube_settings_car'); do('carFront'); assert log()[-1].startswith('set carFront='); back(); back(); back(); assert pg.is_hidden('#body')
        pg.evaluate("UI.link('https://m.youtube.com/watch?v=aaaaaaaaaa2','',{n:'قناة الطبخ',h:'/@cook'})"); shot('tube_link_channel'); targets(pg, 'link channel'); do('hideChannel'); assert any(x.startswith('set hidden=[{"k":"channel","n":"قناة الطبخ","h":"/@cook"},{"k":"word"') for x in log()[-3:]), log()[-3:]; pg.evaluate("UI.link('https://m.youtube.com/watch?v=aaaaaaaaaa2','',null)"); assert pg.locator('[data-do=hideChannel]').count() == 0; back()
        setst(hidden=[]); pg.evaluate("UI.link('https://m.youtube.com/watch?v=aaaaaaaaaa2','',{n:'ق',h:'@x',t:'ع'})"); do('hideChannel'); u = [x for x in log() if x.startswith('undo ')][-1]; pg.evaluate("n=>UI.undo(n)", int(u.split()[1])); assert log()[-1] == 'set hidden=[]'
        # protection: what is wiped is asked twice
        sets('sSafety'); do('shields'); assert log()[-1] == 'set shields=false' or log()[-1].startswith('shields'), log()[-1]; n = len(log()); do('clear'); assert 'clear ' not in log(); do('clear'); assert 'clear ' in log()
        # the app tries itself
        sets('sHelp'); do('copyDiary'); assert 'copy log' in log()[-2:]; do('panel', 'check'); shot('tube_check'); targets(pg, 'check'); do('tryAll'); assert log()[-1] == 'check begin'
        R = [('phone','net',1,'Wi-Fi'),('phone','web',1,'143.0.7499.34'),('phone','notes',0,''),('phone','memory',1,'4.1 / 11.6 GB, 2'),('lists','open',1,'2.3 s'),('lists','read',1,'24'),('lists','chips',-1,'0')]; pg.evaluate("r=>UI.checked({on:true,rows:r.map(x=>({g:x[0],k:x[1],ok:x[2],d:x[3]}))})", R); shot('tube_checking'); assert pg.is_visible('.spin') and pg.is_hidden('[data-do=copyCheck]')
        pg.evaluate("r=>UI.checked({on:false,rows:r.map(x=>({g:x[0],k:x[1],ok:x[2],d:x[3]}))})", R + [('video','play',1,'1.9 s'),('video','quality',1,'1080p / hd2160')]); shot('tube_checked'); targets(pg, 'checked'); assert 'فيه 1' in pg.inner_text('.verdict'); do('copyCheck'); assert 'check copy' in log()[-2:]; do('back'); assert 'check stop' in log()[-3:] and pg.is_visible('[data-arg=check]')
        # sleep timer, from "You"
        while pg.is_visible('#body'): back()
        do('me'); do('choose', 'sleep'); targets(pg, 'sleep page'); do('sleep', '30'); assert any('sleep 30' in x for x in log()[-3:]), log()[-3:]
        while pg.is_visible('#body'): back()
        setst(sleep='end', sleepAt=0); do('me'); assert 'نهاية المقطع' in pg.inner_text('[data-arg=sleep]'); setst(sleep='0'); back()
        # the bar put away by hand: a small button stays, during a video only after a swipe, and never on another site
        sets('sLooks'); do('collapse'); assert log()[-1] == 'layout mini' and pg.is_visible('#mini') and pg.is_hidden('#nav'), log()[-2:]
        setst(url='https://m.youtube.com/watch?v=aaaaaaaaaa1', video=True); assert log()[-1] == 'layout bare'; setst(bar=True); assert log()[-1] == 'layout mini'
        setst(url='https://a.com/', site='a.com', bar=False); assert log()[-1] == 'layout dock' and pg.is_visible('#nav'); setst(url='https://m.youtube.com/', site='m.youtube.com'); assert log()[-1] == 'layout mini'
        pg.set_viewport_size({'width':56,'height':56}); shot('tube_mini'); pg.click('#mini'); assert log()[-1] == 'layout dock' and pg.evaluate("App.get('collapsed')") == ''; pg.set_viewport_size({'width':400,'height':830})
        # somebody else's page
        setst(rail=False, url='https://accounts.google.com/x', site='accounts.google.com', title='G', canBack=True); shot('tube_visit'); targets(pg, 'visit'); assert 'accounts.google.com' in pg.inner_text('#pill') and pg.locator('[data-do=toggleTabs]').count() == 0
        do('toggleMenu'); shot('tube_visit_menu'); do('leaveSite'); assert log()[-1] == 'tube '
        # a small phone, and one on its side
        pg = start(360, 640, car=False, rail=False, ownKeyboard=False, app='youtube', theme='light', night=False); shot, log, setst, key, do = tools(pg); setst(**HOME); do('me'); do('panel', 'settings')
        for x in ALL: do('panel', x); targets(pg, 'small ' + x); shot('small_' + x) if x in ('sQuality', 'sLooks') else None; do('back')
        pg = start(830, 390, car=False, rail=False, ownKeyboard=False, app='youtube'); shot, log, setst, key, do = tools(pg); setst(**HOME); setst(**WATCH, full=True); pg.evaluate("UI.deck('more')"); shot('side_more'); targets(pg, 'side'); assert pg.evaluate('sheet.offsetWidth') == 520
    if 'car' in PARTS:
        # YouTube in the car: buttons that float beside the lists, go, and come back with a touch
        lay = lambda: [x for x in log() if x.startswith('layout')][-1]
        pg = start(800, 480, app='youtube'); shot, log, setst, key, do = tools(pg); setst(**HOME); assert lay() == 'layout float'; pg.wait_for_timeout(300); shot('car_float'); targets(pg, 'car float'); assert pg.locator('#nav button').count() == 1 and pg.evaluate("nav.getBoundingClientRect().right<=72&&innerHeight-nav.getBoundingClientRect().top<=72")
        dim = lambda: pg.evaluate('+getComputedStyle(nav).opacity'); pg.wait_for_timeout(4200); assert lay() == 'layout float' and dim() < .5; pg.evaluate('UI.touched()'); pg.wait_for_timeout(1500); assert dim() == 1; pg.evaluate('UI.touched()'); pg.wait_for_timeout(2600); assert dim() == 1
        do('toggleMenu'); assert lay() == 'layout full:bare'; pg.wait_for_timeout(4300); assert pg.is_visible('#nav') and pg.evaluate("getComputedStyle(nav).opacity") == '1'; shot('car_float_menu'); targets(pg, 'float menu'); assert pg.locator('.tiles button').count() == 10 and pg.evaluate('sheet.scrollHeight<=sheet.clientHeight+1'); do('place', '/feed/history'); assert log()[-1] == 'tubeGo /feed/history'; do('toggleMenu'); do('back'); assert pg.is_hidden('#sheet') and lay() == 'layout float'
        # and over a video, which has the whole screen
        REL = [{'i':'aaaaaaaaaa%d' % i,'t':t} for i, t in enumerate(['دخل مصنع الصين الممنوع ليسرق سره','من المستفيد من نسيان غزة؟','أبو عبيدة ابن الجراح','Short one','هل اكتشفت دول الخليج بديلًا للنفط؟','تلاوة هادئة','رحلة'])]
        NOW = {'playing':True,'at':551,'length':2012,'rate':1,'title':'هل اكتشفت دول الخليج بديلًا للنفط؟ لماذا يخاطرون'}
        setst(url='https://m.youtube.com/watch?v=aaaaaaaaaa9', canBack=True, now=NOW, related=REL, queue=[{'i':'aaaaaaaaaa1','t':'في الدور'}]); assert lay() == 'layout stage' and pg.is_hidden('#nav'); pg.wait_for_timeout(300); pg.evaluate("document.documentElement.style.background='linear-gradient(120deg,#2b6a55,#d9c9a0)'"); shot('car_stage'); targets(pg, 'stage'); assert pg.is_hidden('#stage .strip') and pg.evaluate("document.querySelector('#stage .main').offsetWidth") == 76 and pg.locator('#stage [data-arg=back10],#stage [data-arg=ahead10],#stage [data-do=search]').count() == 0; pg.click('#stage .tools [data-do=strip]'); assert pg.is_visible('#stage .strip'); pg.wait_for_timeout(300); shot('car_stage_strip'); targets(pg, 'stage strip')
        assert pg.locator('#stage .reels button').count() == 7 and pg.locator('#stage .reels em').count() == 1 and '9:1' in pg.inner_text('#stage .now') and '33:32' in pg.inner_text('#stage .all')
        pg.wait_for_timeout(1400); a = pg.inner_text('#stage .now'); assert a in ('9:12','9:13'), a; pg.wait_for_timeout(6600); assert pg.is_hidden('#stage .strip'); assert pg.evaluate("getComputedStyle(document.querySelector('.over')).opacity") == '0'; n = len(log()); pg.mouse.click(400, 180); assert len(log()) == n and pg.evaluate("stage.classList.contains('up')"), 'the first touch only brings the buttons'
        pg.mouse.click(400, 40); pg.wait_for_timeout(400); assert not pg.evaluate("stage.classList.contains('up')"); pg.mouse.click(120, 180); pg.mouse.click(125, 180); assert log()[-1] == 'media back10', log()[-2:]; pg.wait_for_timeout(500); pg.mouse.click(700, 180); pg.wait_for_timeout(60); pg.mouse.click(700, 180); assert log()[-1] == 'media ahead10', log()[-2:]
        pg.evaluate("stage.classList.contains('up')||document.querySelector('#stage').click()"); pg.wait_for_timeout(300); pg.click('#stage .main'); assert log()[-1] == 'media pause'; setst(now=dict(NOW, playing=False)); assert pg.locator('#stage .main').get_attribute('data-arg') == 'play'; pg.wait_for_timeout(4000); assert pg.evaluate("stage.classList.contains('up')"), 'paused, the buttons stay'
        b2 = pg.evaluate("(()=>{var r=document.querySelector('.track').getBoundingClientRect();return [r.left,r.width,r.top+r.height/2]})()"); pg.mouse.move(b2[0]+20, b2[2]); pg.mouse.down(); pg.mouse.move(b2[0]+b2[1]/2, b2[2]); pg.mouse.up(); v2 = float(log()[-1].split()[1]); assert log()[-1].startswith('seekTo') and abs(v2-1006) < 8, log()[-1]; assert pg.inner_text('#stage .now').startswith('16:4')
        pg.wait_for_timeout(400); pg.click('#stage .tools [data-do=strip]'); pg.click('.turn.r'); pg.wait_for_timeout(300); assert pg.evaluate("document.querySelector('.reels').scrollLeft") > 200; shot('car_stage_turned'); pg.click('#stage [data-do=choose1] >> nth=4'); assert log()[-1].startswith('choose aaaaaaaaaa'), log()[-1]; pg.click('#stage [data-do=back]'); assert log()[-1] == 'back '; setst(now=NOW); pg.click('#stage [data-do=toggleMenu]'); assert lay() == 'layout full:bare' and pg.is_hidden('#stage') and pg.is_visible('#nav'); do('back'); assert lay() == 'layout stage'
        setst(url='https://m.youtube.com/', now=None, related=[], queue=[]); assert lay() == 'layout float'
        do('toggleMenu'); do('search'); shot('tube_car_search'); assert pg.locator('.chips').count() == 0 and pg.locator('#suggest .row').count() >= 3
        for c in 'زيت': key(c)
        key('ENTER'); assert any(x.startswith('go https://m.youtube.com/results?search_query=%D8') for x in log()[-3:]), log()[-3:]
        do('toggleMenu'); shot('tube_car_menu'); targets(pg, 'tube car menu'); assert pg.evaluate('sheet.scrollHeight<=sheet.clientHeight+1')
        # the car: the last video in a large sheet, once
        pg = start(800, 480, app='youtube'); shot, log, setst, key, do = tools(pg); setst(**HOME, last=LAST, offer=True); assert pg.is_visible('#sheet') and log()[-1] == 'layout full:bare'; shot('car_offer'); targets(pg, 'car offer'); assert pg.evaluate('sheet.scrollHeight<=sheet.clientHeight+1'); pg.evaluate('UI.back()'); assert 'noOffer ' in log()[-3:] and pg.is_hidden('#sheet'); setst(progress=50); assert pg.is_hidden('#sheet')
        setst(offer=False, progress=100); setst(offer=True); do('goOn'); assert 'goOn ' in log()[-2:]; setst(offer=False, url='https://m.youtube.com/watch?v=aaaaaaaaaa1', again={'mode':'part','from':5,'to':9}, queue=Q); pg.click('#stage [data-do=toggleMenu]'); shot('car_menu_video'); assert pg.locator('[data-do=soundOnly]').count() == 0 and pg.locator('[data-arg=queue]').count() == 1; assert pg.evaluate('sheet.scrollHeight<=sheet.clientHeight+1'), pg.evaluate('[sheet.scrollHeight,sheet.clientHeight]'); assert pg.get_attribute('#sheet [data-do=again]', 'data-arg') == 'off'; do('again', 'off'); assert log()[-1] == 'again off'
        # the user's own car: a smaller screen than most. Nothing may be cut off, or need moving
        pg = start(600, 330, app='youtube'); shot, log, setst, key, do = tools(pg); setst(**HOME); setst(last=LAST, canBack=True); shot('own_home'); fits = lambda: pg.evaluate('sheet.scrollHeight<=sheet.clientHeight+1'); do('toggleMenu'); pg.wait_for_timeout(300); shot('own_menu'); targets(pg, 'own menu'); assert fits() and pg.is_visible('.tiles [data-do=goBack]') and pg.is_visible('.tiles [data-do=goOn]'); pg.click('#sheet [data-do=exit]'); assert log()[-1] == 'exit ' and pg.is_hidden('#sheet'), log()[-3:]
        pg.evaluate("document.documentElement.style.background='linear-gradient(120deg,#2b6a55,#d9c9a0)'"); setst(url='https://m.youtube.com/watch?v=aaaaaaaaaa9', now=NOW, related=REL, model='ready', again={'mode':'off','from':0,'to':0}); pg.wait_for_timeout(300); shot('own_stage'); targets(pg, 'own stage'); pg.click('#stage .tools [data-do=strip]'); pg.wait_for_timeout(300); shot('own_strip'); targets(pg, 'own strip')
        pg.click('#stage .tools [data-do=strip]'); LV = {'v':'aaaaaaaaaa9','have':['hd1080','hd720','large','medium','small','tiny'],'now':'hd1080'}; setst(levels=LV, qFor='qCar', qCar='auto', voiceOnly=True); pg.wait_for_timeout(300); shot('own_tools'); targets(pg, 'own tools'); assert pg.locator('.tool').count() == 4 and pg.inner_text('.tools').strip() == '' and pg.evaluate("document.querySelector('.tools').scrollWidth<=innerWidth")
        pg.click('.tool[data-do=again]'); assert log()[-1] == 'again all'; setst(again={'mode':'all','from':0,'to':0}); assert pg.locator('.tool[data-do=again]').get_attribute('aria-pressed') == 'true'; pg.click('.tool[data-do=again]'); assert log()[-1] == 'again off'; setst(again={'mode':'off','from':0,'to':0}); pg.click('.tool[data-arg=quality]'); pg.wait_for_timeout(200); assert pg.is_visible('.levels'); do('back'); assert pg.is_visible('#stage')
        pg.click('#stage .tools [data-do=strip]')
        r = pg.evaluate("['.top','.mid .main','.strip','.tools'].map(q=>{var b=document.querySelector('#stage '+q).getBoundingClientRect();return [b.top,b.bottom]})"); assert all(r[i][1] <= r[i+1][0]+1 for i in range(3)) and r[3][1] <= 290, r
        pg.click('#stage [data-do=toggleMenu]'); LV = {'v':'aaaaaaaaaa9','have':['hd1080','hd720','large','medium','small','tiny'],'now':'large'}; setst(queue=Q, levels=LV, qFor='qCar', qCar='auto'); pg.wait_for_timeout(300); shot('own_menu_video'); assert pg.is_visible('#sheet [data-do=exit]'); assert fits(), pg.evaluate('[sheet.scrollHeight,sheet.clientHeight]'); pg.click('#sheet [data-arg=quality]'); pg.wait_for_timeout(300); shot('own_quality'); targets(pg, 'own quality'); assert fits() and pg.inner_text('.levels .on') == 'تلقائي' and pg.locator('.levels button').count() == 7; pg.click('#sheet [data-arg=hd720]'); assert 'set qCar=hd720' in log()[-3:] and pg.is_hidden('#sheet')
        pg.click('#stage [data-do=toggleMenu]'); setst(levels=dict(LV, have=['medium','small'], now='medium'), qCar='hd720'); pg.click('#sheet [data-arg=quality]'); assert pg.inner_text('.levels .on') == '360p'; do('back'); pg.wait_for_timeout(200); pg.click('#stage [data-do=toggleMenu]') if pg.is_hidden('#sheet') else None; do('search'); pg.wait_for_timeout(200); shot('own_search')
    print('errors', errs); assert not errs
    b.close(); print('ui ok')
