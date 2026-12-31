/* The app's own buttons over a video on the phone, in the place of YouTube's: how it plays in the middle, and at the top what
   people change while watching. Put into shield.js. Whenever the page isn't as expected this stays away, and YouTube's are there.
   B, C, orders and the rest are shield.js's. */
function videoDeck() {
  var ICONS = {'voices': 'M144,165.68a68,68,0,1,0-71.9,0c-20.65,6.76-39.23,19.39-54.17,37.17a8,8,0,0,0,12.25,10.3C50.25,189.19,77.91,176,108,176s57.75,13.19,77.88,37.15a8,8,0,1,0,12.25-10.3C183.18,185.07,164.6,172.44,144,165.68ZM56,108a52,52,0,1,1,52,52A52.06,52.06,0,0,1,56,108ZM207.36,65.6a108.36,108.36,0,0,1,0,84.8,8,8,0,0,1-7.36,4.86,8,8,0,0,1-7.36-11.15,92.26,92.26,0,0,0,0-72.22,8,8,0,0,1,14.72-6.29ZM248,108a139,139,0,0,1-11.29,55.15,8,8,0,0,1-14.7-6.3,124.43,124.43,0,0,0,0-97.7,8,8,0,1,1,14.7-6.3A139,139,0,0,1,248,108Z', 'repeat': 'M24,128A72.08,72.08,0,0,1,96,56H204.69L194.34,45.66a8,8,0,0,1,11.32-11.32l24,24a8,8,0,0,1,0,11.32l-24,24a8,8,0,0,1-11.32-11.32L204.69,72H96a56.06,56.06,0,0,0-56,56,8,8,0,0,1-16,0Zm200-8a8,8,0,0,0-8,8,56.06,56.06,0,0,1-56,56H51.31l10.35-10.34a8,8,0,0,0-11.32-11.32l-24,24a8,8,0,0,0,0,11.32l24,24a8,8,0,0,0,11.32-11.32L51.31,200H160a72.08,72.08,0,0,0,72-72A8,8,0,0,0,224,120Z', 'hd': 'M176,72H152a8,8,0,0,0-8,8v96a8,8,0,0,0,8,8h24a56,56,0,0,0,0-112Zm0,96H160V88h16a40,40,0,0,1,0,80Zm-64,8V136H56v40a8,8,0,0,1-16,0V80a8,8,0,0,1,16,0v40h56V80a8,8,0,0,1,16,0v96a8,8,0,0,1-16,0ZM24,48a8,8,0,0,1,8-8H224a8,8,0,0,1,0,16H32A8,8,0,0,1,24,48ZM232,208a8,8,0,0,1-8,8H32a8,8,0,0,1,0-16H224A8,8,0,0,1,232,208Z', 'gear': 'M128,80a48,48,0,1,0,48,48A48.05,48.05,0,0,0,128,80Zm0,80a32,32,0,1,1,32-32A32,32,0,0,1,128,160Zm109.94-52.79a8,8,0,0,0-3.89-5.4l-29.83-17-.12-33.62a8,8,0,0,0-2.83-6.08,111.91,111.91,0,0,0-36.72-20.67,8,8,0,0,0-6.46.59L128,41.85,97.88,25a8,8,0,0,0-6.47-.6A112.1,112.1,0,0,0,54.73,45.15a8,8,0,0,0-2.83,6.07l-.15,33.65-29.83,17a8,8,0,0,0-3.89,5.4,106.47,106.47,0,0,0,0,41.56,8,8,0,0,0,3.89,5.4l29.83,17,.12,33.62a8,8,0,0,0,2.83,6.08,111.91,111.91,0,0,0,36.72,20.67,8,8,0,0,0,6.46-.59L128,214.15,158.12,231a7.91,7.91,0,0,0,3.9,1,8.09,8.09,0,0,0,2.57-.42,112.1,112.1,0,0,0,36.68-20.73,8,8,0,0,0,2.83-6.07l.15-33.65,29.83-17a8,8,0,0,0,3.89-5.4A106.47,106.47,0,0,0,237.94,107.21Zm-15,34.91-28.57,16.25a8,8,0,0,0-3,3c-.58,1-1.19,2.06-1.81,3.06a7.94,7.94,0,0,0-1.22,4.21l-.15,32.25a95.89,95.89,0,0,1-25.37,14.3L134,199.13a8,8,0,0,0-3.91-1h-.19c-1.21,0-2.43,0-3.64,0a8.08,8.08,0,0,0-4.1,1l-28.84,16.1A96,96,0,0,1,67.88,201l-.11-32.2a8,8,0,0,0-1.22-4.22c-.62-1-1.23-2-1.8-3.06a8.09,8.09,0,0,0-3-3.06l-28.6-16.29a90.49,90.49,0,0,1,0-28.26L61.67,97.63a8,8,0,0,0,3-3c.58-1,1.19-2.06,1.81-3.06a7.94,7.94,0,0,0,1.22-4.21l.15-32.25a95.89,95.89,0,0,1,25.37-14.3L122,56.87a8,8,0,0,0,4.1,1c1.21,0,2.43,0,3.64,0a8.08,8.08,0,0,0,4.1-1l28.84-16.1A96,96,0,0,1,188.12,55l.11,32.2a8,8,0,0,0,1.22,4.22c.62,1,1.23,2,1.8,3.06a8.09,8.09,0,0,0,3,3.06l28.6,16.29A90.49,90.49,0,0,1,222.9,142.12Z', 'down': 'M213.66,101.66l-80,80a8,8,0,0,1-11.32,0l-80-80A8,8,0,0,1,53.66,90.34L128,164.69l74.34-74.35a8,8,0,0,1,11.32,11.32Z', 'playFill': 'M240,128a15.74,15.74,0,0,1-7.6,13.51L88.32,229.65a16,16,0,0,1-16.2.3A15.86,15.86,0,0,1,64,216.13V39.87a15.86,15.86,0,0,1,8.12-13.82,16,16,0,0,1,16.2.3L232.4,114.49A15.74,15.74,0,0,1,240,128Z', 'pauseFill': 'M216,48V208a16,16,0,0,1-16,16H160a16,16,0,0,1-16-16V48a16,16,0,0,1,16-16h40A16,16,0,0,1,216,48ZM96,32H56A16,16,0,0,0,40,48V208a16,16,0,0,0,16,16H96a16,16,0,0,0,16-16V48A16,16,0,0,0,96,32Z', 'prevFill': 'M208,47.88V208.12a16,16,0,0,1-24.43,13.43L64,146.77V216a8,8,0,0,1-16,0V40a8,8,0,0,1,16,0v69.23L183.57,34.45A15.95,15.95,0,0,1,208,47.88Z', 'nextFill': 'M208,40V216a8,8,0,0,1-16,0V146.77L72.43,221.55A15.95,15.95,0,0,1,48,208.12V47.88A15.95,15.95,0,0,1,72.43,34.45L192,109.23V40a8,8,0,0,1,16,0Z', 'whole': 'M216,48V88a8,8,0,0,1-16,0V56H168a8,8,0,0,1,0-16h40A8,8,0,0,1,216,48ZM88,200H56V168a8,8,0,0,0-16,0v40a8,8,0,0,0,8,8H88a8,8,0,0,0,0-16Zm120-40a8,8,0,0,0-8,8v32H168a8,8,0,0,0,0,16h40a8,8,0,0,0,8-8V168A8,8,0,0,0,208,160ZM88,40H48a8,8,0,0,0-8,8V88a8,8,0,0,0,16,0V56H88a8,8,0,0,0,0-16Z', 'part': 'M152,96V48a8,8,0,0,1,16,0V88h40a8,8,0,0,1,0,16H160A8,8,0,0,1,152,96ZM96,152H48a8,8,0,0,0,0,16H88v40a8,8,0,0,0,16,0V160A8,8,0,0,0,96,152Zm112,0H160a8,8,0,0,0-8,8v48a8,8,0,0,0,16,0V168h40a8,8,0,0,0,0-16ZM96,40a8,8,0,0,0-8,8V88H48a8,8,0,0,0,0,16H96a8,8,0,0,0,8-8V48A8,8,0,0,0,96,40Z', 'cc': 'M224,48H32A16,16,0,0,0,16,64V192a16,16,0,0,0,16,16H224a16,16,0,0,0,16-16V64A16,16,0,0,0,224,48Zm0,144H32V64H224V192ZM118.92,151.71A8,8,0,0,1,116,162.64a40,40,0,1,1,0-69.28,8,8,0,1,1-8,13.85,24,24,0,1,0,0,41.58A8,8,0,0,1,118.92,151.71Zm80,0A8,8,0,0,1,196,162.64a40,40,0,1,1,0-69.28,8,8,0,1,1-8,13.85,24,24,0,1,0,0,41.58A8,8,0,0,1,198.92,151.71Z', 'ccOn': 'M224,48H32A16,16,0,0,0,16,64V192a16,16,0,0,0,16,16H224a16,16,0,0,0,16-16V64A16,16,0,0,0,224,48ZM116,162.64a40,40,0,1,1,0-69.28,8,8,0,1,1-8,13.85,24,24,0,1,0,0,41.58,8,8,0,0,1,8,13.85Zm80,0a40,40,0,1,1,0-69.28,8,8,0,1,1-8,13.85,24,24,0,1,0,0,41.58,8,8,0,0,1,8,13.85Z'};
  var arabic = C.arabic !== false, w = function (ar, en) { return arabic ? ar : en; };
  var host = null, root = null, el = {}, on = false, up = false, gone = 0, drag = -1, last = { at: 0, side: 0, n: 0, was: false }, flashed = 0, waitedSince = 0, shown = {};
  var CSS = ':host{all:initial;display:block;position:absolute;z-index:40;overflow:hidden;color:#fff;font:500 13px/1.3 system-ui,sans-serif;direction:ltr;touch-action:pan-y;user-select:none;-webkit-user-select:none;-webkit-tap-highlight-color:transparent}'
    + ':host([hidden]){display:none}:host([data-full]){position:fixed;inset:0!important;width:auto!important;height:auto!important}*{box-sizing:border-box}'
    + '.all{position:absolute;inset:0;opacity:0;visibility:hidden;transition:opacity .18s,visibility .18s;background:rgba(0,0,0,.42)}.up .all{opacity:1;visibility:visible}'
    + 'button{all:unset;box-sizing:border-box;width:44px;height:44px;display:grid;place-items:center;flex:none;border-radius:22px;cursor:pointer;-webkit-tap-highlight-color:transparent}button:active{opacity:.55}button:focus-visible{outline:2px solid #fff;outline-offset:-3px}svg{width:22px;height:22px;fill:currentColor;display:block}'
    + '.top{position:absolute;top:2px;left:4px;right:4px;display:flex;align-items:center}.top.ar{direction:rtl}.name{flex:1;min-width:0;overflow:hidden;white-space:nowrap;text-overflow:ellipsis;font-size:15px;padding:0 8px;visibility:hidden}'
    // a dark disc, smaller than what answers to a finger; white when it is on
    + '.q::before{content:"";position:absolute;width:36px;height:36px;border-radius:18px;background:rgba(0,0,0,.5);z-index:-1}.q{position:relative;z-index:0;place-items:center}.q svg{width:20px;height:20px}.q.on{color:#0f0f0f}.q.on::before{background:#fff}'
    + '.mid{position:absolute;inset:0;display:flex;align-items:center;justify-content:center;gap:34px;pointer-events:none}.mid button{pointer-events:auto;width:48px;height:48px}.mid svg{width:26px;height:26px}.mid .main{width:56px;height:56px;border-radius:28px;background:#fff;color:#0f0f0f}.mid .main svg{width:28px;height:28px}'
    + '.wait .main svg{display:none}.wait .main::after{content:"";width:26px;height:26px;border-radius:13px;border:3px solid rgba(0,0,0,.2);border-top-color:#0f0f0f;animation:t .8s linear infinite}@keyframes t{to{transform:rotate(1turn)}}'
    + '.low{position:absolute;left:12px;right:4px;bottom:0;height:44px;display:flex;align-items:center;font-variant-numeric:tabular-nums;font-size:12.5px;text-shadow:0 0 3px rgba(0,0,0,.6)}'
    + '.bar{flex:1;align-self:stretch;position:relative;margin:0 12px;touch-action:none;cursor:pointer;outline:0}.bar:focus-visible{outline:2px solid #fff}.bar i{position:absolute;left:0;top:20px;height:4px;border-radius:2px;background:rgba(255,255,255,.35)}.bar .all1{right:0}.bar .has{background:rgba(255,255,255,.4)}.bar .at,.line i{background:#ff0033}.bar b{position:absolute;top:15px;width:14px;height:14px;margin-left:-7px;border-radius:7px;background:#ff0033}.held .bar b{transform:scale(1.35)}'
    + '.live .bar{visibility:hidden}'
    + '.line{position:absolute;left:0;right:0;bottom:0;height:2px;background:rgba(255,255,255,.25)}.line i{display:block;height:2px;width:0}.up .line,:host([data-full]) .line{display:none}'
    + '.tap{position:absolute;top:0;bottom:0;width:38%;display:grid;place-items:center;align-content:center;gap:4px;background:rgba(255,255,255,.18);font-size:14px;font-weight:600;opacity:0;transition:opacity .2s;pointer-events:none;text-shadow:0 0 4px rgba(0,0,0,.7)}.tap.l{left:0;border-radius:0 50% 50% 0/0 100% 100% 0}.tap.r{right:0;border-radius:50% 0 0 50%/100% 0 0 100%}.tap.on{opacity:1}'
    + ':host([data-full]) .top{top:max(10px,env(safe-area-inset-top));left:max(20px,env(safe-area-inset-left));right:max(20px,env(safe-area-inset-right));gap:8px}:host([data-full]) .name{visibility:visible}:host([data-full]) .mid{gap:64px}:host([data-full]) .mid .main{width:68px;height:68px;border-radius:34px}:host([data-full]) .mid svg{width:32px;height:32px}'
    + ':host([data-full]) .low{left:max(28px,env(safe-area-inset-left));right:max(20px,env(safe-area-inset-right));bottom:max(12px,env(safe-area-inset-bottom));font-size:14px}'
    + '@media (prefers-reduced-motion:reduce){.all,.tap{transition:none}}';
  // the page takes no HTML written as text
  function make(tag, cls, into) { var e = document.createElement(tag); if (cls) e.className = cls; if (into) into.appendChild(e); return e; }
  function draw(b, icon) {
    if (b.icon === icon) return;
    b.icon = icon;
    var NS = 'http://www.w3.org/2000/svg', s = document.createElementNS(NS, 'svg'), p = document.createElementNS(NS, 'path');
    s.setAttribute('viewBox', '0 0 256 256');
    s.setAttribute('aria-hidden', 'true');
    p.setAttribute('d', ICONS[icon]);
    s.appendChild(p);
    b.replaceChildren(s);
  }
  function button(into, icon, name, act, cls) {
    var b = make('button', cls, into);
    b.type = 'button';
    b.setAttribute('aria-label', name);
    draw(b, icon);
    b.addEventListener('click', function () { act(); wake(); });
    return b;
  }
  function text(e, t) { if (e.textContent !== t) e.textContent = t; }
  function clock(s) {
    s = Math.max(0, Math.floor(s));
    var h = Math.floor(s / 3600), m = Math.floor(s / 60) % 60, two = function (n) { return (n < 10 ? '0' : '') + n; };
    return (h ? h + ':' + two(m) : m) + ':' + two(s % 60);
  }
  function box() { return document.getElementById('movie_player'); }
  /** The video these buttons are for, or null. */
  function video() {
    var p = box();
    return p && (playing && playing.tagName === 'VIDEO' && p.contains(playing) ? playing : p.querySelector('video'));
  }
  /** Whether it can be told for sure that a video of the page is there to be played, and nothing of YouTube's lies over it. */
  function wants() {
    if (!C.tube || !C.deck || C.car || location.pathname !== '/watch' || !document.body || document.documentElement.hasAttribute('data-dera-floating')) return false;
    var p = box(), v = video(), f = document.fullscreenElement;
    if (!p || !v || v.ended || document.querySelector('.ad-showing') || f && (f.tagName === 'VIDEO' || !f.contains(p))) return false;
    // out of sight, where YouTube says why a video can't be played
    if (!f && p.getBoundingClientRect().height < 40 && v.getBoundingClientRect().height < 40) return false;
    var state = p.getPlayerState ? p.getPlayerState() : 1;
    // not begun, ended, or waiting to be begun: YouTube has a screen of its own for that
    if (state === -1 && !on || state === 0 || state === 5) return false;
    return on || v.readyState > 0 && (!v.paused || v.currentTime > 0);
  }
  function build() {
    host = document.createElement('div');
    host.setAttribute('data-dera-deck-box', '');
    root = host.attachShadow({ mode: 'open' });
    var s = new CSSStyleSheet();
    s.replaceSync(CSS);
    root.adoptedStyleSheets = [s];
    el.face = make('div', '', root);
    el.line = make('i', '', make('div', 'line', el.face));
    el.l = make('div', 'tap l', el.face);
    el.r = make('div', 'tap r', el.face);
    var all = make('div', 'all', el.face), mid = make('div', 'mid', all), top = make('div', 'top' + (arabic ? ' ar' : ''), all), low = make('div', 'low', all);
    el.small = button(top, 'down', w('تصغير الفيديو', 'Make it small'), function () { if (document.fullscreenElement) document.exitFullscreen(); else B.deck('small'); });
    el.name = make('div', 'name', top);
    el.name.dir = 'auto';
    el.voice = button(top, 'voices', w('بدون موسيقى', 'No music'), function () { B.deck('voice'); }, 'q');
    el.again = button(top, 'repeat', w('تكرار', 'Repeat'), function () { setAgain(again.mode === 'off' ? 'all' : 'off'); paint(); }, 'q');
    el.hd = button(top, 'hd', w('الجودة', 'Quality'), function () { B.deck('quality'); }, 'q');
    el.gear = button(top, 'gear', w('إعدادات الفيديو', 'Video settings'), function () { B.deck('more'); }, 'q');
    button(mid, 'prevFill', w('السابق', 'Previous'), function () { orders.prev(); });
    el.play = button(mid, 'pauseFill', w('تشغيل أو إيقاف', 'Play or pause'), function () { var v = video(); if (v && !v.paused) orders.pause(); else orders.play(); setTimeout(paint, 60); }, 'main');
    button(mid, 'nextFill', w('التالي', 'Next'), function () { if (C.queue) B.deck('next'); else orders.next(); });
    el.now = make('span', '', low);
    el.bar = make('div', 'bar', low);
    el.bar.tabIndex = 0;
    el.bar.setAttribute('role', 'slider');
    el.bar.setAttribute('aria-label', w('موضع الفيديو', 'Place in the video'));
    make('i', 'all1', el.bar);
    el.has = make('i', 'has', el.bar);
    el.at = make('i', 'at', el.bar);
    el.dot = make('b', '', el.bar);
    el.end = make('span', '', low);
    el.cc = button(low, 'cc', w('الترجمة', 'Subtitles'), captions);
    el.full = button(low, 'whole', w('ملء الشاشة', 'Full screen'), whole);
    ['pointerdown', 'pointermove', 'pointerup', 'pointercancel'].forEach(function (t) { el.bar.addEventListener(t, slide); });
    el.bar.addEventListener('keydown', function (e) { var by = { ArrowLeft: -5, ArrowRight: 5 }[e.key]; if (by) { e.preventDefault(); orders.step(by); wake(); } });
    el.face.style.cssText = 'position:absolute;inset:0';
    el.face.addEventListener('click', tap);
    // YouTube listens to the same place, for buttons of its own that aren't there now
    ['click', 'dblclick', 'touchstart', 'touchmove', 'touchend', 'pointerdown', 'pointerup', 'mousedown', 'mouseup', 'keydown', 'keyup'].forEach(function (t) {
      host.addEventListener(t, function (e) { e.stopPropagation(); }, { passive: true });
    });
  }
  function slide(e) {
    var v = video(), r = el.bar.getBoundingClientRect();
    if (!v || !isFinite(v.duration)) return;
    if (e.type === 'pointerdown') { drag = 0; el.bar.setPointerCapture(e.pointerId); el.face.classList.add('held'); }
    if (drag < 0) return;
    // where a finger was taken away by something else, nothing was chosen
    if (e.type === 'pointercancel') drag = -1;
    else {
      drag = Math.max(0, Math.min(1, (e.clientX - r.left) / r.width)) * v.duration;
      if (e.type === 'pointerup') { moveTo(v, drag); shown = { to: drag, at: Date.now() }; drag = -1; }
    }
    if (drag < 0) el.face.classList.remove('held');
    wake();
    paint();
  }
  /** Once shows the buttons or puts them away; twice at a side moves ten seconds, and every further tap ten more. */
  function tap(e) {
    // by the way it came: a pressed button may have a new picture by now, and the old one is in no button any more
    if (e.composedPath().some(function (x) { return x.tagName === 'BUTTON' || x === el.bar; })) return;
    var r = host.getBoundingClientRect(), x = (e.clientX - r.left) / r.width, side = x < .4 ? -1 : x > .6 ? 1 : 0, now = Date.now(), v = video();
    if (side && side === last.side && now - last.at < (last.n ? 700 : 320) && v && isFinite(v.duration)) {
      last.n++;
      last.at = now;
      orders.step(10 * side);
      show10(side, last.n * 10);
      if (last.n === 1) { if (last.was) wake(); else rest1(); }
      return;
    }
    last = { at: now, side: side, n: 0, was: up };
    if (up) rest1(); else wake();
  }
  function show10(side, n) {
    var t = side < 0 ? el.l : el.r;
    (side < 0 ? el.r : el.l).classList.remove('on');
    text(t, (side < 0 ? '−' : '+') + n + ' ' + w('ث', 's'));
    t.classList.add('on');
    clearTimeout(flashed);
    flashed = setTimeout(function () { t.classList.remove('on'); }, 600);
  }
  function wake() {
    up = true;
    el.face.classList.add('up');
    paint();
    clearTimeout(gone);
    gone = setTimeout(function () { var v = video(); if (drag >= 0) return wake(); if (v && !v.paused) rest1(); }, 3000);
  }
  function rest1() { clearTimeout(gone); up = false; el.face.classList.remove('up'); }
  function whole() {
    if (document.fullscreenElement) return document.exitFullscreen();
    // its own button also tells YouTube's page
    var b = document.querySelector('#player-control-container .fullscreen-icon') || document.querySelector('.fullscreen-icon'), p = box();
    if (b) b.click();
    setTimeout(function () { var f = p && (document.getElementById('player-container-id') || p); if (f && !document.fullscreenElement) f.requestFullscreen().catch(function () {}); }, b ? 350 : 0);
  }
  function subtitled() { var p = box(), t = p && p.getOption && p.getOption('captions', 'track'); return !!(t && t.languageCode); }
  /** On: Arabic when there is any, or else what is spoken. */
  function captions() {
    var p = box();
    if (!p || !p.setOption) return;
    if (subtitled()) { p.setOption('captions', 'track', {}); setTimeout(paint, 200); return; }
    var tracks = tracksOf(p), ar = tracks.filter(function (t) { return /^ar/.test(t.languageCode); }), one = ar.filter(function (t) { return t.kind !== 'asr'; })[0] || ar[0] || tracks[0];
    if (!one) return show(w('لا توجد ترجمة لهذا الفيديو', 'No subtitles for this video'));
    var pick = { languageCode: one.languageCode, kind: one.kind || '' };
    if (arabic && !/^ar/.test(one.languageCode)) pick.translationLanguage = { languageCode: 'ar', languageName: 'Arabic' };
    if (p.loadModule) p.loadModule('captions');
    // the part of the player that shows them may still be loading
    [0, 900].forEach(function (ms) { setTimeout(function () { safely(function () { p.setOption('captions', 'track', pick); paint(); }); }, ms); });
  }
  function paint() {
    var v = on && video();
    if (!v) return;
    var live = !isFinite(v.duration), all = live ? 0 : v.duration || 0, at = drag >= 0 ? drag : shown.at && Date.now() - shown.at < 1200 ? shown.to : v.currentTime, part = all ? Math.min(100, at / all * 100) : 0;
    el.line.style.width = part + '%';
    if (!up) return;
    var waits = !v.paused && v.readyState < 3;
    if (!waits) waitedSince = 0; else if (!waitedSince) waitedSince = Date.now();
    el.face.classList.toggle('wait', waits && Date.now() - waitedSince > 300);
    el.face.classList.toggle('live', live);
    draw(el.play, v.paused ? 'playFill' : 'pauseFill');
    text(el.now, live ? w('مباشر', 'Live') : clock(at));
    text(el.end, live ? '' : clock(all));
    el.at.style.width = el.dot.style.left = part + '%';
    var has = 0;
    for (var i = 0; i < v.buffered.length; i++) if (v.buffered.start(i) <= v.currentTime + 1) has = v.buffered.end(i);
    el.has.style.width = (all ? Math.min(100, has / all * 100) : 0) + '%';
    el.bar.setAttribute('aria-valuetext', clock(at));
    el.bar.setAttribute('aria-valuenow', Math.round(part));
    [[el.voice, !!C.voice], [el.again, again.mode !== 'off']].forEach(function (x) { x[0].classList.toggle('on', x[1]); x[0].setAttribute('aria-pressed', x[1]); });
    var cc = subtitled(), f = !!document.fullscreenElement;
    draw(el.cc, cc ? 'ccOn' : 'cc');
    el.cc.setAttribute('aria-pressed', cc);
    draw(el.full, f ? 'part' : 'whole');
    if (f) text(el.name, document.title.replace(/ - YouTube$/, ''));
  }
  /** Puts them where the video is, or takes them away. */
  function arrange() {
    var want = false;
    safely(function () { want = wants(); });
    if (want !== on) {
      on = want;
      document.documentElement.toggleAttribute('data-dera-deck', on);
      if (B.decked) B.decked(on);
      if (on && !host) build();
      if (host) host.hidden = !on;
      if (on) { shown = {}; if (video().paused) wake(); else rest1(); }
    }
    if (!on) return;
    var p = box(), f = document.fullscreenElement, into = f || document.getElementById('player-container-id') || p.parentElement || document.body;
    if (host.parentElement !== into) into.appendChild(host);
    host.toggleAttribute('data-full', !!f);
    if (!f) {
      // measured from where it is now, whatever the page counts places from
      var r = p.getBoundingClientRect(), v = video().getBoundingClientRect(), h = host.getBoundingClientRect(), s = host.style;
      if (r.height < 40) r = v;
      var x = (parseFloat(s.left) || 0) + r.left - h.left, y = (parseFloat(s.top) || 0) + r.top - h.top;
      if (Math.abs(r.left - h.left) > .5 || !s.left) s.left = x + 'px';
      if (Math.abs(r.top - h.top) > .5 || !s.top) s.top = y + 'px';
      if (Math.abs(r.width - h.width) > .5) s.width = r.width + 'px';
      if (Math.abs(r.height - h.height) > .5) s.height = r.height + 'px';
    }
    paint();
  }
  // no YouTube's while ours are there: seen or not, they would take the finger
  addCss('html[data-dera-deck] #player-control-container,html[data-dera-deck] #player-control-container *,html[data-dera-deck] #player-control-overlay,html[data-dera-deck] #player-control-overlay *,html[data-dera-deck] ytm-custom-control,html[data-dera-deck] ytm-custom-control *{visibility:hidden!important;pointer-events:none!important}');
  ['playing', 'pause', 'ended', 'loadeddata', 'waiting', 'seeked'].forEach(function (t) {
    document.addEventListener(t, function (e) {
      if (!e.target || e.target.tagName !== 'VIDEO') return;
      safely(arrange);
      if (on && t === 'pause' && e.target === video() && !e.target.ended) wake();
      else if (on && t === 'playing' && up) wake();
    }, true);
  });
  document.addEventListener('timeupdate', function (e) { if (on && e.target === video()) safely(paint); }, true);
  document.addEventListener('fullscreenchange', function () { safely(arrange); setTimeout(function () { safely(arrange); }, 350); if (on) wake(); });
  window.addEventListener('resize', function () { safely(arrange); });
  window.addEventListener('dera-place', function () { safely(arrange); });
  every(function () { safely(arrange); }, 500);
  return arrange;
}
