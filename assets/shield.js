/* Runs in every frame before the page's own scripts. B is the app's side of it (PageBridge.java). */
(function () {
  'use strict';
  var B = window._dera;
  if (!B || window.__deraCmd) return;
  var host = location.hostname, isTop = window === window.top, C;
  try { C = JSON.parse(B.conf(host, isTop)); } catch (e) { return; }
  var youtube = /(^|\.)youtube(-nocookie)?\.com$/.test(host);
  function define(obj, name, desc) { try { desc.configurable = true; Object.defineProperty(obj, name, desc); } catch (e) {} }
  function safely(f) { try { f(); } catch (e) {} }

  /* ---------- hiding ads ---------- */
  var sheets = [];
  function addCss(css) {
    if (!css) return;
    var s = new CSSStyleSheet();
    s.replaceSync(css);
    sheets.push(s);
    keepCss();
  }
  // a page that sets its own list of sheets drops ours
  function keepCss() {
    var have = Array.prototype.slice.call(document.adoptedStyleSheets);
    var missing = sheets.filter(function (s) { return have.indexOf(s) < 0; });
    if (missing.length) document.adoptedStyleSheets = have.concat(missing);
  }
  function watchNames() {
    var seen = Object.create(null), fresh = [], queue = [], timer = 0;
    function note(el) {
      var id = el.id, i, k;
      if (typeof id === 'string' && id && !seen[k = '#' + id]) { seen[k] = 1; fresh.push(k); }
      var list = el.classList;
      for (i = 0; list && i < list.length; i++) if (!seen[k = '.' + list[i]]) { seen[k] = 1; fresh.push(k); }
    }
    function flush() {
      timer = 0;
      queue.forEach(function (n) {
        note(n);
        var all = n.querySelectorAll('[class],[id]');
        for (var i = 0; i < all.length; i++) note(all[i]);
      });
      queue = [];
      if (fresh.length) { addCss(B.names(host, fresh.join('\n'))); fresh = []; }
      keepCss();
    }
    function later() { if (!timer) timer = setTimeout(flush, 120); }
    function begin() {
      queue.push(document.documentElement);
      flush();
      new MutationObserver(function (records) {
        for (var i = 0; i < records.length; i++) {
          var r = records[i];
          if (r.type === 'attributes') { note(r.target); continue; }
          for (var j = 0; j < r.addedNodes.length; j++) if (r.addedNodes[j].nodeType === 1) queue.push(r.addedNodes[j]);
        }
        if (queue.length || fresh.length) later();
      }).observe(document.documentElement, { childList: true, subtree: true, attributes: true, attributeFilter: ['class', 'id'] });
    }
    if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', begin, { once: true }); else begin();
  }

  /* ---------- a page that nobody sees and that is silent does nothing ---------- */
  var asleep = false, rounds = [], setEvery = window.setInterval.bind(window), stopEvery = window.clearInterval.bind(window);
  /** Like setInterval, but not while the page rests. */
  function every(fn, ms) { var x = { fn: fn, ms: ms, id: asleep ? 0 : setEvery(fn, ms) }; rounds.push(x); }
  function rest(on) {
    if (on === asleep) return;
    asleep = on;
    rounds.forEach(function (x) {
      if (on) { stopEvery(x.id); x.id = 0; } else { x.id = setEvery(x.fn, x.ms); safely(x.fn); }
    });
  }

  /* ---------- YouTube ads: take them out of the answer before the player reads it ---------- */
  var AD_KEYS = ['adPlacements', 'playerAds', 'adSlots', 'adBreakHeartbeatParams'];
  function prune(o) {
    if (!o || typeof o !== 'object') return o;
    safely(function () {
      var targets = [o, o.playerResponse, o.response && o.response.playerResponse];
      if (Array.isArray(o)) o.forEach(function (x) { if (x && x.playerResponse) targets.push(x.playerResponse); });
      targets.forEach(function (t) {
        if (t && typeof t === 'object') AD_KEYS.forEach(function (k) { if (k in t) delete t[k]; });
      });
    });
    return o;
  }
  function youtubeAds() {
    JSON.parse = new Proxy(JSON.parse, { apply: function (f, self, args) { return prune(Reflect.apply(f, self, args)); } });
    Response.prototype.json = new Proxy(Response.prototype.json, {
      apply: function (f, self, args) { return Reflect.apply(f, self, args).then(prune); }
    });
    var first;
    define(window, 'ytInitialPlayerResponse', { get: function () { return first; }, set: function (v) { first = prune(v); } });
    // whatever still gets through is skipped
    var skippedAt = 0;
    every(function () {
      var player = document.querySelector('.ad-showing,.ad-interrupting');
      if (!player || Date.now() - skippedAt < 3000) return;
      skippedAt = Date.now();
      var video = player.querySelector('video');
      if (video && isFinite(video.duration) && video.duration > 0 && video.duration < 200) video.currentTime = video.duration;
      var skip = player.querySelector('.ytp-ad-skip-button,.ytp-ad-skip-button-modern,.ytp-skip-ad-button');
      if (skip) skip.click();
    }, 400);
  }

  /* ---------- fingerprinting: small differences that change with every site and every start of the app ---------- */
  function fingerprint() {
    var seed = 0, text = C.seed + '|' + host.split('.').slice(-2).join('.');
    for (var i = 0; i < text.length; i++) seed = (seed * 31 + text.charCodeAt(i)) >>> 0;
    function noise(d) {
      if (d.length < 64) return;
      for (var n = 0, x = seed || 1; n < 6; n++) { x = (x * 1103515245 + 12345) >>> 0; d[(x % (d.length >> 2)) * 4 + n % 3] ^= 1; }
    }
    var get = CanvasRenderingContext2D.prototype.getImageData;
    CanvasRenderingContext2D.prototype.getImageData = new Proxy(get, {
      apply: function (f, self, args) { var r = Reflect.apply(f, self, args); safely(function () { noise(r.data); }); return r; }
    });
    ['toDataURL', 'toBlob'].forEach(function (name) {
      HTMLCanvasElement.prototype[name] = new Proxy(HTMLCanvasElement.prototype[name], {
        apply: function (f, self, args) {
          var use = self;
          safely(function () {
            if (!self.width || !self.height || self.width * self.height > 4e6) return;
            var copy = document.createElement('canvas');
            copy.width = self.width; copy.height = self.height;
            var g = copy.getContext('2d');
            g.drawImage(self, 0, 0);
            var data = Reflect.apply(get, g, [0, 0, copy.width, copy.height]);
            noise(data.data);
            g.putImageData(data, 0, 0);
            use = copy;
          });
          return Reflect.apply(f, use, args);
        }
      });
    });
    define(Navigator.prototype, 'hardwareConcurrency', { get: function () { return 8; } });
    define(Navigator.prototype, 'deviceMemory', { get: function () { return 8; } });
    safely(function () { delete Navigator.prototype.getBattery; });
  }

  /* ---------- the size of the window ----------
     A page in the small floating window sees a window much smaller than the screen. YouTube takes that for its own
     background play, which needs a subscription, and stops every video. */
  [['outerWidth', 'width'], ['outerHeight', 'height']].forEach(function (k) {
    define(window, k[0], { get: function () { return screen[k[1]]; }, set: function () {} });
  });

  /* ---------- playing: tell the app, and keep the sound when the picture goes away ---------- */
  var playing = null, handlers = {}, meta = null, reportTimer = 0;
  every(function () { if (playing && !playing.paused) report(); }, 10000);
  function audible(m) { return m && !m.paused && !m.ended && !m.muted && m.volume > 0 && !(m.duration < 3); }
  function report() { if (!reportTimer) reportTimer = setTimeout(sendReport, 200); }
  function sendReport() {
    reportTimer = 0;
    if (!playing) return;
    var info = navigator.mediaSession && navigator.mediaSession.metadata || meta || {};
    var art = info.artwork && info.artwork.length ? info.artwork[info.artwork.length - 1].src : '';
    // a page that says nothing of its video yet
    if (!art && watchId()) art = 'https://i.ytimg.com/vi/' + watchId() + '/hqdefault.jpg';
    B.media(audible(playing), String(info.title || (isTop ? document.title.replace(/ - YouTube$/, '') : '')), String(info.artist || host), String(art || ''),
      playing.videoWidth || 0, playing.videoHeight || 0, isFinite(playing.duration) ? playing.duration : 0, playing.currentTime || 0, playing.playbackRate || 1, watchId());
  }
  ['play', 'playing', 'pause', 'ended', 'volumechange', 'emptied', 'durationchange', 'loadedmetadata', 'resize', 'seeked', 'ratechange'].forEach(function (type) {
    document.addEventListener(type, function (e) {
      var m = e.target;
      if (!(m instanceof HTMLMediaElement)) return;
      if (audible(m)) { playing = m; wanted = true; }
      if (m !== playing) return;
      report();
      if (type === 'playing') resumedAt = Date.now();
      if (type === 'pause' && !m.ended) paused();
      // it is over: leaving the page is no reason to begin it again
      if (type === 'ended') wanted = false;
    }, true);
  });

  /* Some sites, YouTube first, stop the sound when the app is behind another one, in the small window or the screen is
     off. Nobody can touch the page then, so a pause that didn't come through the app's own buttons is the site's, and is
     undone. Three times at most: a site that insists would otherwise stutter for as long as it is open. */
  var away = !!C.away, awayAt = away ? Date.now() : 0, wanted = false, tries = 0, retry = 0, touchedAt = 0, oddPauseAt = 0, resumedAt = 0;
  ['pointerdown', 'keydown'].forEach(function (t) { window.addEventListener(t, function () { touchedAt = Date.now(); }, true); });
  function note(what) {
    B.note(what + ' | away ' + away + ', page ' + vis.get.call(document) + ', window ' + innerWidth + 'x' + innerHeight + ', tries ' + tries);
  }
  function paused() {
    if (away) {
      note('paused' + (wanted ? ' by the site' : ''));
      if (Date.now() - resumedAt > 30000) tries = 0;
      return recover();
    }
    // just before we hear that the screen went away: no finger was near it
    if (wanted && Date.now() - touchedAt > 1000) oddPauseAt = Date.now();
    wanted = false;
  }
  function recover() {
    clearTimeout(retry);
    if (!away || !wanted || !playing || !playing.paused) return;
    if (tries >= 3) { wanted = false; note('gave up'); return; }
    var leaving = Date.now() - awayAt < 10000;
    // later on it may be a call or another app: wait until our own sound is surely out of the way, then ask
    retry = setTimeout(function () {
      if (!away || !wanted || !playing.paused) return;
      if (B.soundTaken(!leaving)) { wanted = false; note('sound taken'); return; }
      tries++;
      stillThere();
      start();
      note('started again');
      recover();
    }, leaving ? [300, 1500, 4000][tries] : 12000);
  }
  function start() {
    var p = document.getElementById('movie_player');
    if (p && p.playVideo && (!playing || p.contains(playing))) p.playVideo();
    else if (handlers.play) handlers.play({ action: 'play' });
    else if (playing) playing.play();
  }
  /** "Video paused. Continue watching?" */
  function stillThere() {
    ['ytmusic-you-there-renderer', 'ytm-confirm-dialog-renderer', 'yt-confirm-dialog-renderer'].forEach(function (s) {
      var d = document.querySelector(s), b = d ? d.querySelectorAll('button') : [];
      if (b.length === 1) b[0].click();
    });
  }
  if (!('mediaSession' in navigator)) {
    define(Navigator.prototype, 'mediaSession', { value: {
      get metadata() { return meta; },
      set metadata(v) { meta = v; report(); },
      playbackState: 'none',
      setActionHandler: function (name, f) { handlers[name] = f; },
      setPositionState: function () {}
    } });
    if (!window.MediaMetadata) window.MediaMetadata = function (o) { Object.assign(this, { title: '', artist: '', album: '', artwork: [] }, o); };
  } else {
    var set = navigator.mediaSession.setActionHandler;
    navigator.mediaSession.setActionHandler = function (name, f) { handlers[name] = f; return set.apply(this, arguments); };
  }
  /* ---------- quality: once for every video, so the page's own gear still works. "auto" is the best the video has, as long
     as the network and the phone keep up with it; YouTube's own choice goes by the size of the picture, which is small in a car ---------- */
  var LEVELS = ['tiny', 'small', 'medium', 'large', 'hd720', 'hd1080', 'hd1440', 'hd2160', 'highres'], qualityDone = '', qualityPick = '', levelsTold = '';
  // how high "auto" may go now: less after it stuttered, and more again after a while
  var ceiling = LEVELS.length - 1, loweredAt = 0, stalls = [], stalledAt = 0, frames = null;
  function levelsOf(p) { return (p.getAvailableQualityLevels() || []).map(function (q) { return LEVELS.indexOf(q); }).filter(function (i) { return i >= 0; }).sort(function (a, b) { return a - b; }); }
  function player() {
    var p = document.getElementById('movie_player');
    return /^(m|www)\.youtube/.test(host) && p && p.setPlaybackQualityRange && p.getAvailableQualityLevels && !p.classList.contains('ad-showing') ? p : null;
  }
  function quality() {
    var p = player();
    if (!p || !C.quality) return;
    // a video in a list that isn't to play still loads its beginning: as little of it as there is
    var idle = C.tube && (C.noPreviews || C.busy) && !/^\/(watch|shorts|live|clip|embed)/.test(location.pathname), best = idle ? 'tiny' : C.quality;
    if (loweredAt && Date.now() - loweredAt > 300000) { ceiling = LEVELS.length - 1; loweredAt = 0; }
    // a phone's own screen shows no more than 1440 lines, nor does a car's more than what 1080 brings to it
    var most = best === 'auto' ? Math.min(ceiling, LEVELS.indexOf(C.car ? 'hd1080' : 'hd1440')) : LEVELS.indexOf(best);
    var id = p.getVideoData && (p.getVideoData() || {}).video_id || location.search, key = id + ' ' + best + ' ' + most;
    if (key === qualityDone) return;
    var have = levelsOf(p);
    if (!have.length) return;
    var fits = have.filter(function (i) { return i <= most; });
    qualityDone = key;
    qualityPick = LEVELS[fits.length ? fits[fits.length - 1] : have[0]];
    p.setPlaybackQualityRange(qualityPick, qualityPick);
    note('quality ' + qualityPick + ' of ' + LEVELS[have[have.length - 1]] + (best === 'auto' ? ', auto' : ''));
    [2500, 6000, 12000].forEach(function (ms, i) { setTimeout(function () { safely(function () { held(key, i); }); }, ms); });
  }
  /** A player that wasn't ready lets it pass, so it is looked at again. */
  function held(key, turn) {
    var p = player(), v = playing, got = p && p.getPlaybackQuality && p.getPlaybackQuality();
    if (!p || key !== qualityDone) return;
    if (LEVELS.indexOf(got) >= 0 && LEVELS.indexOf(got) < LEVELS.indexOf(qualityPick) && turn < 2) {
      p.setPlaybackQualityRange(qualityPick, qualityPick);
      if (p.setPlaybackQuality) p.setPlaybackQuality(qualityPick);
    }
    if (turn === 2) note('quality is ' + got + (v ? ', ' + v.videoWidth + 'x' + v.videoHeight : ''));
    safely(tellLevels);
  }
  /** What this video has and what is shown, for the app's menu. */
  function tellLevels() {
    var p = player(), id = watchId();
    if (!p || !C.tube || !id) return;
    var now = JSON.stringify({ v: id, have: levelsOf(p).reverse().map(function (i) { return LEVELS[i]; }), now: p.getPlaybackQuality ? p.getPlaybackQuality() : '' });
    if (now === levelsTold) return;
    levelsTold = now;
    B.levels(now);
  }
  function lower(why) {
    var at = LEVELS.indexOf(qualityPick);
    if (C.quality !== 'auto' || at < 3) return;
    ceiling = at - 1;
    loweredAt = Date.now();
    stalls = [];
    frames = null;
    note('quality lower: ' + why);
    quality();
  }
  if (youtube) {
    ['playing', 'loadedmetadata'].forEach(function (t) {
      document.addEventListener(t, function () { safely(quality); setTimeout(function () { safely(quality); safely(tellLevels); }, 1500); }, true);
    });
    var movedAt = 0;
    ['seeking', 'loadstart'].forEach(function (t) { document.addEventListener(t, function () { movedAt = Date.now(); stalledAt = 0; }, true); });
    document.addEventListener('waiting', function (e) { if (e.target === playing && Date.now() - movedAt > (C.voice ? 15000 : 6000)) stalledAt = Date.now(); }, true);
    document.addEventListener('playing', function () {
      var long = stalledAt ? Date.now() - stalledAt : 0;
      stalledAt = 0;
      if (long < 700) return;
      stalls = stalls.filter(function (t) { return Date.now() - t < 90000; }).concat(Date.now());
      if (stalls.length >= 2 || long > 6000) lower('waited ' + long + ' ms');
    }, true);
    // pictures that come too late for the phone
    every(function () { safely(function () {
      var v = playing, q = v && !v.paused && !away && v.getVideoPlaybackQuality && v.getVideoPlaybackQuality(), was = frames;
      frames = q ? { v: v, all: q.totalVideoFrames, lost: q.droppedVideoFrames, at: Date.now() } : null;
      if (stalledAt && Date.now() - stalledAt > 8000) { stalledAt = 0; lower('stands still'); }
      if (!q || !was || was.v !== v || Date.now() - movedAt < 12000 || q.totalVideoFrames - was.all < 60) return;
      if ((q.droppedVideoFrames - was.lost) / (q.totalVideoFrames - was.all) > .25) lower('lost ' + (q.droppedVideoFrames - was.lost) + ' of ' + (q.totalVideoFrames - was.all));
    }); }, 8000);
  }

  /* ---------- the sleep timer that waits for the end of the video: stop just before it, or the next one begins ---------- */
  var asleepAt = 0;
  document.addEventListener('timeupdate', function (e) {
    var m = e.target;
    if (!C.sleep || m !== playing || m.paused || !isFinite(m.duration) || m.duration < 3 || document.querySelector('.ad-showing')) return;
    if (m.duration - m.currentTime < .6 * Math.max(1, m.playbackRate)) sleepNow(m);
  }, true);
  document.addEventListener('ended', function (e) { if (C.sleep && e.target === playing && !document.querySelector('.ad-showing')) sleepNow(e.target); }, true);
  document.addEventListener('playing', function (e) { if (Date.now() - asleepAt < 12000 && Date.now() - touchedAt > 1000) { wanted = false; e.target.pause(); } }, true);
  function sleepNow(m) {
    C.sleep = false;
    asleepAt = Date.now();
    wanted = false;
    m.pause();
    B.slept();
  }

  /* ---------- words over the video ---------- */
  var sign = null, signGone = 0;
  function show(text, stay) {
    hideSign();
    var r = playing && playing.getBoundingClientRect();
    sign = document.createElement('div');
    sign.textContent = text;
    sign.setAttribute('style', 'all:initial;position:fixed;z-index:2147483647;left:50%;top:' + Math.max(12, (r ? r.top : 0) + 12) + 'px;transform:translateX(-50%);padding:6px 16px;border-radius:18px;background:rgba(0,0,0,.65);color:#fff;font:600 16px/1.4 system-ui,sans-serif;white-space:nowrap;pointer-events:none');
    (document.fullscreenElement || document.body).appendChild(sign);
    if (!stay) signGone = setTimeout(hideSign, 2000);
  }
  function hideSign() { clearTimeout(signGone); if (sign) sign.remove(); sign = null; }

  /* ---------- what the maker of a video advertises inside it, as people marked it. Skipped once: going back to it shows it ---------- */
  var cuts = [], cutsFor = '';
  function videoNow() {
    var p = document.getElementById('movie_player');
    return p && p.getVideoData && (p.getVideoData() || {}).video_id || '';
  }
  /** The video of this page, or nothing while it isn't about one, or an advertisement is on. */
  function watchId() {
    if (!youtube || !isTop || location.pathname !== '/watch' || document.querySelector('.ad-showing')) return '';
    var p = document.getElementById('movie_player');
    return p && p.getVideoData ? videoNow() : new URLSearchParams(location.search).get('v') || '';
  }
  function moveTo(m, to) {
    var p = document.getElementById('movie_player');
    if (p && p.seekTo && p.contains(m)) p.seekTo(to, true); else m.currentTime = to;
  }
  function askCuts() {
    var id = C.sponsor && isTop && videoNow();
    if (!id || id === cutsFor) return;
    cutsFor = id;
    cuts = [];
    B.segments(id);
  }
  function takeCuts(json) {
    // the answer is about every video whose hash begins alike
    var mine = JSON.parse(json).filter(function (x) { return x.videoID === cutsFor; })[0];
    cuts = mine ? mine.segments.filter(function (x) { return x.actionType === 'skip' && x.category === 'sponsor' && x.segment[1] - x.segment[0] > 1; }).map(function (x) { return { from: x.segment[0], to: x.segment[1] }; }) : [];
    if (cuts.length) note('sponsors ' + cuts.length);
  }
  if (youtube) {
    document.addEventListener('playing', function () { safely(askCuts); }, true);
    document.addEventListener('timeupdate', function (e) {
      var m = e.target;
      if (!cuts.length || m !== playing || videoNow() !== cutsFor || document.querySelector('.ad-showing')) return;
      cuts.forEach(function (c) {
        if (c.done || m.currentTime < c.from || m.currentTime > c.to - .5) return;
        c.done = true;
        m.currentTime = Math.min(c.to, m.duration || c.to);
        if (!away) show(/^ar/i.test(navigator.language) ? 'تم تخطي إعلان داخل المقطع' : 'Skipped a sponsor');
      });
    }, true);
  }

  /* ---------- back at the place where the video was left ---------- */
  var resume = C.resume;
  function goOn(e) {
    var m = e.target, id = resume && watchId();
    if (!id || !(m.duration > 0)) return;
    var at = resume.at;
    if (id === resume.id && m.currentTime < at - 5 && at < m.duration - 1) moveTo(m, at);
    resume = null;
  }
  if (resume) ['playing', 'timeupdate'].forEach(function (t) { document.addEventListener(t, function (e) { if (resume) safely(function () { goOn(e); }); }, true); });

  /* ---------- the whole video, or a part of it, again and again. Only this video: the next one plays as always ---------- */
  var again = { mode: 'off', id: '', from: 0, to: 0 }, againSoon = 0;
  function setAgain(how) {
    var m = playing, id = watchId(), step = /^(from|to)([+-]\d+)?$/.exec(how);
    if (!m || !id || !isFinite(m.duration)) return B.again('off', 0, 0);
    if (step) {
      var by = parseInt(step[2], 10), end = m.duration;
      if (step[1] === 'from') {
        again.from = Math.max(0, Math.min(end - 1, by ? again.from + by : m.currentTime));
        if (again.to < again.from + 1) again.to = end;
      } else {
        again.to = Math.min(end, Math.max(again.from + 1, by ? again.to + by : m.currentTime));
      }
      again.mode = 'part';
    } else {
      again = { mode: how, from: how === 'part' ? m.currentTime : 0, to: m.duration };
    }
    again.id = id;
    B.again(again.mode, again.from, again.to);
    round(m);
  }
  function round(m) {
    clearTimeout(againSoon);
    if (again.mode === 'off' || m !== playing || m.paused) return;
    var id = watchId();
    if (!id) return;
    if (id !== again.id) { again.mode = 'off'; return B.again('off', 0, 0); }
    var left = (again.to - m.currentTime) / Math.max(.25, m.playbackRate);
    // the page hears of the time four times a second only, which would cut or miss the end
    if (left > .6) return;
    if (left > .15) againSoon = setTimeout(function () { round(m); }, (left - .1) * 1000);
    else if (C.sleep) sleepNow(m);
    else moveTo(m, again.from);
  }
  if (youtube && isTop) {
    document.addEventListener('timeupdate', function (e) { if (again.mode !== 'off') round(e.target); }, true);
    // before YouTube hears it and goes to the next video
    window.addEventListener('ended', function (e) {
      if (again.mode === 'off' || e.target !== playing || C.sleep || watchId() !== again.id) return;
      e.stopImmediatePropagation();
      moveTo(e.target, again.from);
      start();
    }, true);
  }

  /* ---------- what the user put next, before YouTube goes where it wants ---------- */
  if (youtube && isTop) window.addEventListener('ended', function (e) {
    if (!C.queue || !C.tube || C.sleep || again.mode !== 'off' || e.target !== playing || !watchId()) return;
    e.stopImmediatePropagation();
    B.over();
  }, true);

  /* ---------- searches in YouTube's own box get the words for versions without music, when the user asked for it.
     The first address is replaced, so the back button doesn't return to it ---------- */
  var PLAIN = { beat: 'بدون ايقاع', music: 'بدون موسيقى' };
  function plainSearch() {
    if (!C.tube || !PLAIN[C.plain] || location.pathname !== '/results') return;
    var u = new URL(location.href), words = u.searchParams.get('search_query') || u.searchParams.get('q') || '';
    if (!words.trim() || /بدون|بلا /.test(words)) return;
    u.searchParams.delete('q');
    u.searchParams.set('search_query', words.trim() + ' ' + PLAIN[C.plain]);
    location.replace(u.href);
  }
  if (youtube && isTop) {
    safely(plainSearch);
    if (window.navigation) navigation.addEventListener('currententrychange', function () { safely(plainSearch); });
  }

  /* ---------- Arabic subtitles by themselves, when something else is spoken. Once for a video, so they can be turned off ---------- */
  var subbedFor = '', subTries = 0, subbing = false, ARABIC = /[\u0600-\u06ff]/;
  /** What the video has of them, those YouTube wrote down by itself too. */
  function tracksOf(p) {
    var a = p.getPlayerResponse && p.getPlayerResponse() || {};
    return a.captions && a.captions.playerCaptionsTracklistRenderer && a.captions.playerCaptionsTracklistRenderer.captionTracks
      || p.getOption && p.getOption('captions', 'tracklist', { includeAsr: true }) || [];
  }
  function subtitles() {
    var p = document.getElementById('movie_player'), id = watchId();
    if (!C.captions || C.captions === 'off' || !id || id === subbedFor || !p || !p.setOption) return;
    var answer = p.getPlayerResponse && p.getPlayerResponse() || {}, about = answer.videoDetails || {};
    if (about.videoId && about.videoId !== id) return;
    var tracks = tracksOf(p);
    var heard = tracks.filter(function (t) { return t.kind === 'asr'; })[0], made = tracks.filter(function (t) { return /^ar/.test(t.languageCode) && t.kind !== 'asr'; })[0], pick = null;
    // YouTube writes down by itself what is spoken; without that the title has to tell
    if (heard ? !/^ar/.test(heard.languageCode) : !ARABIC.test(about.title || document.title)) {
      if (made) pick = { languageCode: made.languageCode };
      else if (C.captions === 'any' && tracks.length) {
        var from = heard || tracks[0];
        pick = { languageCode: from.languageCode, kind: from.kind || '', translationLanguage: { languageCode: 'ar', languageName: 'Arabic' } };
      }
    }
    if (pick) {
      if (p.loadModule) p.loadModule('captions');
      p.setOption('captions', 'track', pick);
      subbing = true;
      // the part of the player that shows them may still be loading
      if (++subTries < 2) return;
      note('subtitles ' + (made ? 'made' : 'translated'));
    } else if (subbing) {
      // it would keep them for a video that needs none
      p.setOption('captions', 'track', {});
      subbing = false;
    } else if (!tracks.length && ++subTries < 2) return;
    subbedFor = id;
    subTries = 0;
  }
  if (youtube && isTop) document.addEventListener('playing', function () { [300, 2000].forEach(function (wait) { setTimeout(function () { safely(subtitles); }, wait); }); }, true);

  /* ---------- the app's own buttons over the video ---------- */
  /*deck.js*/
  var arrangeDeck = null;
  if (youtube && isTop && typeof videoDeck === 'function') safely(function () { arrangeDeck = videoDeck(); });

  /* ---------- a finger held on the video: twice the speed until it lets go ---------- */
  if (youtube) (function () {
    var timer = 0, held = null, rate = 1, x = 0, y = 0;
    var NOT = 'button,a,input,textarea,select,[role="slider"],[role="dialog"],[class*="progress" i],[class*="ProgressBar"],ytm-bottom-sheet-renderer,bottom-sheet-container';
    function let_go() {
      clearTimeout(timer);
      if (!held) return false;
      held.playbackRate = rate;
      held = null;
      hideSign();
      return true;
    }
    window.addEventListener('touchstart', function (e) {
      let_go();
      var m = playing, t = e.touches[0], under = e.composedPath && e.composedPath()[0] || e.target;
      if (e.touches.length !== 1 || location.pathname !== '/watch' || away || !m || m.paused || m.tagName !== 'VIDEO' || under.closest && under.closest(NOT)) return;
      var r = m.getBoundingClientRect();
      if (!document.fullscreenElement && (t.clientX < r.left || t.clientX > r.right || t.clientY < r.top || t.clientY > r.bottom)) return;
      x = t.clientX;
      y = t.clientY;
      rate = m.playbackRate;
      timer = setTimeout(function () {
        if (m.paused) return;
        held = m;
        m.playbackRate = rate < 2 ? 2 : 3;
        show(m.playbackRate + 'x', true);
      }, 500);
    }, { capture: true, passive: true });
    window.addEventListener('touchmove', function (e) {
      var t = e.touches[0];
      if (!held && (Math.abs(t.clientX - x) > 10 || Math.abs(t.clientY - y) > 10)) clearTimeout(timer);
    }, { capture: true, passive: true });
    ['touchend', 'touchcancel'].forEach(function (type) {
      window.addEventListener(type, function (e) {
        // the page would take it for a tap, and show its buttons
        if (let_go()) { if (e.cancelable) e.preventDefault(); e.stopImmediatePropagation(); }
      }, { capture: true, passive: false });
    });
    window.addEventListener('contextmenu', function (e) { if (held) { e.preventDefault(); e.stopImmediatePropagation(); } }, true);
  })();

  function keepsPlaying() { return youtube || audible(playing); }
  ['hidden', 'webkitHidden'].forEach(function (k) {
    var d = Object.getOwnPropertyDescriptor(Document.prototype, k);
    if (d) define(document, k, { get: function () { return keepsPlaying() ? false : d.get.call(document); } });
  });
  var vis = Object.getOwnPropertyDescriptor(Document.prototype, 'visibilityState');
  define(document, 'visibilityState', { get: function () { return keepsPlaying() ? 'visible' : vis.get.call(document); } });
  ['visibilitychange', 'webkitvisibilitychange'].forEach(function (t) {
    window.addEventListener(t, function (e) { if (keepsPlaying()) e.stopImmediatePropagation(); }, true);
  });

  /* ---------- full screen: no black bars unless asked for ---------- */
  var fitted = null;
  function biggestVideo(root) {
    var best = null, area = 0;
    [].forEach.call(root.querySelectorAll('video'), function (v) {
      var r = v.getBoundingClientRect(), a = r.width * r.height;
      if (a >= area) { area = a; best = v; }
    });
    return best;
  }
  /* Where the picture of the page's video is. Once a video has ended YouTube takes it away and shows its own screen in the
     same place, so then it is the place of the player, or the one that was read last. */
  var seenAt = null;
  function pictureBox(v) {
    var p = youtube && document.getElementById('movie_player'), r = v && v.getBoundingClientRect(), id = watchId();
    function there(r) { return r.width > 40 && r.height > 40 && r.bottom > 0 && r.right > 0 && r.left < innerWidth; }
    if (r && there(r) && (!p || p.contains(v) || !p.querySelector('video'))) {
      seenAt = { id: id, y: window.scrollY, wide: innerWidth, r: r };
      return r;
    }
    // no further up than what is still of the player's size: the page itself is no picture
    for (var e = p, i = 0; e && e !== document.body && i < 5; e = e.parentElement, i++) {
      var b = e.getBoundingClientRect();
      if (b.width > innerWidth / 2 && b.height > 80 && b.height < innerHeight * .85) return b;
    }
    return seenAt && seenAt.id === id && seenAt.wide === innerWidth && Math.abs(seenAt.y - window.scrollY) < 2 ? seenAt.r : r;
  }
  /** The video of the page's own player, also when it isn't shown; not one that plays in the list under it. */
  function pageVideo() {
    var p = youtube && document.getElementById('movie_player');
    return p && biggestVideo(p) || biggestVideo(document);
  }
  function fit() {
    var f = document.fullscreenElement;
    if (fitted) { fitted.removeAttribute('data-dera-fit'); fitted = null; }
    if (!f || f.tagName === 'IFRAME') return;
    fitted = f.tagName === 'VIDEO' ? f : biggestVideo(f);
    if (fitted) fitted.setAttribute('data-dera-fit', C.fill);
  }
  document.addEventListener('fullscreenchange', function () { fit(); setTimeout(fit, 600); });
  addCss(['cover', 'contain', 'fill'].map(function (m) {
    return 'video[data-dera-fit="' + m + '"]{object-fit:' + m + '!important;left:0!important;top:0!important;margin:0!important;'
      + 'width:100vw!important;height:100vh!important;max-width:none!important;max-height:none!important;transform:none!important}';
  }).join('\n'));

  /* ---------- the small floating window: the video alone, over everything ---------- */
  var floating = 0, frame = null, alone = false, staged = false;
  function pip(now) {
    clearInterval(floating);
    floating = 0;
    unmark();
    if (!now) { frame = null; if (alone) setAlone(true); else if (staged) { staged = false; setStage(true); } return; }
    // players rebuild their page when its size changes
    floating = setInterval(mark, 400);
    mark();
  }
  /* Small over the rest of YouTube the page keeps its size, and only the place of the video is seen of it. Whatever the
     page has there, a list over the video or a part further down, the video has to be on top. */
  function setAlone(on) {
    var was = alone;
    alone = on;
    if (document.documentElement && document.documentElement.getAttribute('data-dera-floating') === '') return;
    clearInterval(floating);
    floating = 0;
    unmark();
    if (on) {
      floating = setInterval(markAlone, 400);
      markAlone();
    } else if (was) {
      var v = biggestVideo(document);
      // grown back it is what was asked for, and not the place that was read before
      if (v && v.getBoundingClientRect().bottom < 40) window.scrollTo(0, 0);
      if (staged) { staged = false; setStage(true); }
    }
    if (youtube) window.dispatchEvent(new Event('dera-place'));
  }
  /* In the car the video has the whole screen, without YouTube's own way there, which wants a touch. The app's buttons lie over it. */
  function setStage(on) {
    if (on === staged) return;
    staged = on;
    if (alone || document.documentElement && document.documentElement.getAttribute('data-dera-floating') === '') return;
    clearInterval(floating);
    floating = 0;
    unmark();
    if (on) {
      floating = setInterval(markStage, 400);
      markStage();
    }
  }
  function markStage() {
    var root = document.documentElement;
    if (!root) return;
    root.setAttribute('data-dera-fill', C.fill);
    var v = playing && playing.tagName === 'VIDEO' && playing.isConnected ? playing : biggestVideo(document);
    if (v && v.hasAttribute('data-dera-float') && root.hasAttribute('data-dera-floating')) return;
    if (v) {
      unmark();
      v.setAttribute('data-dera-float', '');
      for (var e = v.parentElement; e; e = e.parentElement) e.setAttribute('data-dera-way', '');
    }
    root.setAttribute('data-dera-floating', 'stage');
  }
  function markAlone() {
    if (document.fullscreenElement) return;
    var v = playing && playing.tagName === 'VIDEO' && playing.isConnected ? playing : pageVideo(), root = document.documentElement;
    if (!root || v && v.hasAttribute('data-dera-float') && root.hasAttribute('data-dera-floating')) return;
    // nothing there yet: black until there is
    if (!v) return root.setAttribute('data-dera-floating', 'alone');
    unmark();
    var r = pictureBox(v), there = r.top > -5 && r.width > innerWidth / 2 && r.height > 40;
    root.style.setProperty('--dera-top', (there ? Math.max(0, r.top) : 0) + 'px');
    root.style.setProperty('--dera-high', (there ? r.height : innerWidth * 9 / 16) + 'px');
    v.setAttribute('data-dera-float', '');
    for (var e = v.parentElement; e; e = e.parentElement) e.setAttribute('data-dera-way', '');
    root.setAttribute('data-dera-floating', 'alone');
  }
  function unmark() {
    [].forEach.call(document.querySelectorAll('[data-dera-way],[data-dera-float]'), function (e) {
      e.removeAttribute('data-dera-way');
      e.removeAttribute('data-dera-float');
    });
    if (document.documentElement) document.documentElement.removeAttribute('data-dera-floating');
  }
  function mark() {
    if (document.fullscreenElement) return unmark();
    var v = frame || (playing && playing.tagName === 'VIDEO' && playing.isConnected ? playing : biggestVideo(document));
    if (!v) return;
    if (!isTop) window.parent.postMessage({ dera: 'floating' }, '*');
    if (v.hasAttribute('data-dera-float') && document.documentElement.hasAttribute('data-dera-floating')) return;
    unmark();
    v.setAttribute('data-dera-float', '');
    for (var e = v.parentElement; e; e = e.parentElement) e.setAttribute('data-dera-way', '');
    document.documentElement.setAttribute('data-dera-floating', '');
  }
  window.addEventListener('message', function (e) {
    if (!floating || alone || staged || !e.data || e.data.dera !== 'floating') return;
    [].forEach.call(document.querySelectorAll('iframe'), function (f) { if (f.contentWindow === e.source) frame = f; });
    mark();
  }, true);
  addCss('html[data-dera-floating],html[data-dera-floating] body{overflow:hidden!important;background:#000!important}'
    + 'html[data-dera-floating] body *{visibility:hidden!important}'
    + 'html[data-dera-floating] [data-dera-way]{transform:none!important;filter:none!important;perspective:none!important;contain:none!important;will-change:auto!important;'
    + 'overflow:visible!important;clip-path:none!important;opacity:1!important;content-visibility:visible!important;container-type:normal!important;backdrop-filter:none!important}'
    + 'html[data-dera-floating] [data-dera-float]{display:block!important;visibility:visible!important;position:fixed!important;left:0!important;top:0!important;width:100vw!important;height:100vh!important;'
    + 'max-width:none!important;max-height:none!important;min-width:0!important;min-height:0!important;margin:0!important;border:0!important;transform:none!important;object-fit:contain!important;'
    + 'background:#000!important;z-index:2147483647!important;opacity:1!important}'
    + 'html[data-dera-floating="alone"] [data-dera-float]{top:var(--dera-top)!important;height:var(--dera-high)!important}'
    + 'html[data-dera-floating="stage"][data-dera-fill="cover"] [data-dera-float]{object-fit:cover!important}html[data-dera-floating="stage"][data-dera-fill="fill"] [data-dera-float]{object-fit:fill!important}');

  /* ---------- typing with the app's own keyboard ---------- */
  function active() {
    var a = document.activeElement;
    for (;;) {
      if (a && a.shadowRoot && a.shadowRoot.activeElement) a = a.shadowRoot.activeElement;
      else return a;
    }
  }
  function field(el) {
    if (!el) return '';
    if (el.isContentEditable || el.tagName === 'TEXTAREA') return el.readOnly ? '' : 'text';
    if (el.tagName !== 'INPUT' || el.readOnly || el.disabled) return '';
    var t = el.type;
    if (/^(number|tel)$/.test(t)) return 'number';
    if (/^(email|url|password)$/.test(t)) return t;
    return /^(text|search)$/.test(t) ? t : '';
  }
  document.addEventListener('focusin', function () { if (C.keyboard && isTop) B.field(field(active())); }, true);
  document.addEventListener('focusout', function () {
    if (C.keyboard && isTop) setTimeout(function () { if (!field(active())) B.field(''); }, 150);
  }, true);
  function enter(el) {
    var o = { key: 'Enter', code: 'Enter', keyCode: 13, which: 13, bubbles: true, cancelable: true };
    var go = el.dispatchEvent(new KeyboardEvent('keydown', o));
    go = el.dispatchEvent(new KeyboardEvent('keypress', o)) && go;
    if (go) {
      if (el.tagName === 'INPUT') { if (el.form) el.form.requestSubmit(); } else document.execCommand('insertLineBreak');
    }
    el.dispatchEvent(new KeyboardEvent('keyup', o));
  }

  /* ---------- reading view: the article alone, over the page ---------- */
  function reader() {
    var old = document.getElementById('dera-reader');
    if (old) { old.remove(); document.documentElement.style.removeProperty('overflow'); return 'off'; }
    if (!window.Readability) return 'load';
    var a = new window.Readability(document.cloneNode(true), { serializer: function (el) { return el; } }).parse();
    if (!a || !a.content || a.length < 300) return 'none';
    var box = document.createElement('div'), root = box.attachShadow({ mode: 'open' }), style = new CSSStyleSheet();
    style.replaceSync(':host{all:initial;position:fixed;inset:0;z-index:2147483647;overflow-y:auto;background:#000;color:#ededed;font:400 19px/1.85 system-ui,"Noto Sans Arabic",sans-serif}'
      + 'main{max-width:38em;margin:0 auto;padding:28px 22px 90px;overflow-wrap:anywhere}h1{font-size:1.55em;line-height:1.4;margin:0 0 .4em}h2,h3{line-height:1.45}small{color:#a0a0a0}'
      + 'img,video,figure,iframe{max-width:100%!important;height:auto;margin:1em 0}a{color:inherit;text-underline-offset:.25em}pre{overflow-x:auto}table{display:block;overflow-x:auto}'
      + '@media (prefers-color-scheme:light){:host{background:#fff;color:#1a1a1a}small{color:#646464}}');
    root.adoptedStyleSheets = [style];
    var main = document.createElement('main'), h = document.createElement('h1'), by = document.createElement('small');
    h.textContent = a.title || document.title;
    by.textContent = [a.byline, a.siteName || host].filter(Boolean).join(' · ');
    // the article often starts with its own title
    [].slice.call(a.content.querySelectorAll('h1,h2'), 0, 2).forEach(function (x) { if (x.textContent.trim() === h.textContent.trim()) x.remove(); });
    main.append(h, by, document.adoptNode(a.content));
    main.dir = a.dir || document.documentElement.dir || (/[\u0600-\u06ff]/.test(a.title) ? 'rtl' : 'ltr');
    root.append(main);
    box.id = 'dera-reader';
    document.documentElement.append(box);
    document.documentElement.style.setProperty('overflow', 'hidden', 'important');
    return 'on';
  }

  var SHARE = /^(share|مشاركة|المشاركة)$/i;

  /* ---------- orders from the app ---------- */
  var orders = {
    play: function () {
      asleepAt = 0;
      wanted = true;
      tries = 0;
      start();
    },
    pause: function () { wanted = false; if (playing) playing.pause(); },
    step: function (by) { if (playing) moveTo(playing, Math.max(0, Math.min((playing.duration || Infinity) - 1, playing.currentTime + by))); },
    queue: function (waiting) { C.queue = waiting; },
    car: function (look) { C.car = look; fronted = ''; safely(quality); safely(carPage); safely(front); if (arrangeDeck) safely(arrangeDeck); },
    front: function (on) { C.front = on; fronted = ''; safely(front); },
    more: more,
    chip: chip,
    probe: probe,
    trial: trial,
    online: online,
    choose: choose,
    scroll: function (way) { window.scrollBy(0, way * Math.round(innerHeight * .82)); },
    soundOnly: function (on) { C.soundOnly = on; asApp(); },
    seek: function (to) {
      if (playing) moveTo(playing, to);
    },
    away: function (now) {
      // said again when the small window goes as well: the site may notice, and that is a new leaving
      if (now === away && !now) return;
      away = now;
      tries = 0;
      if (!away) return;
      awayAt = Date.now();
      if (awayAt - oddPauseAt < 1500) wanted = true;
      if (playing) note('left, ' + (playing.paused ? 'paused' : 'playing'));
      recover();
    },
    pip: pip,
    tube: function (on) { C.tube = on; asApp(); safely(cleanRules); },
    go: go,
    mini: function (on) { C.mini = on; },
    alone: setAlone,
    busy: function (on) { C.busy = on; safely(stopPreviews); },
    noShorts: function (on) { C.noShorts = on; asApp(); },
    deck: function (on) { C.deck = on; if (arrangeDeck) safely(arrangeDeck); },
    speed: function (to) {
      var p = document.getElementById('movie_player');
      if (p && p.setPlaybackRate) p.setPlaybackRate(to);
      if (playing && playing.playbackRate !== to) playing.playbackRate = to;
    },
    sponsor: function (on) { C.sponsor = on; cutsFor = ''; cuts = []; safely(askCuts); },
    segments: function (json) { safely(function () { takeCuts(json); }); },
    again: setAgain,
    captions: function (how) { C.captions = how; subbedFor = ''; subTries = 0; safely(subtitles); },
    noPreviews: function (on) { C.noPreviews = on; },
    plain: function (how) { C.plain = how; },
    voiceOnly: function (on) { C.voice = on; },
    voiced: function (answer) { if (voiced) voiced(answer.slice(1), answer[0] === '+'); },
    rest: rest,
    clean: function (json) { C.clean = JSON.parse(json); safely(cleanRules); },
    seen: function (id) { if (C.clean && C.clean.watched) { C.clean.seen.push(id); safely(cleanRules); } },
    channel: function (link) { var o = null; safely(function () { o = channelOf(link); }); return o; },
    quality: function (best) { C.quality = best; quality(); },
    sleep: function (atEnd) { C.sleep = atEnd; },
    reader: reader,
    next: function () { skip('nexttrack', 'nextVideo'); },
    prev: function () { skip('previoustrack', 'previousVideo'); },
    fill: function (mode) { C.fill = mode; fit(); },
    keyboard: function (on) { C.keyboard = on; if (on && isTop) B.field(field(active())); },
    type: function (t) { document.execCommand('insertText', false, t); },
    erase: function () { document.execCommand('delete'); },
    enter: function () { var a = active(); if (a) enter(a); },
    done: function () { var a = active(); if (a && a.blur) a.blur(); }
  };
  /* ---------- the app looks after itself: what works on the page that is open now ---------- */
  function seen(e) { var r = e.getBoundingClientRect(); return r.width > 1 && r.height > 1 && getComputedStyle(e).visibility !== 'hidden'; }
  function probe() {
    var out = { path: location.pathname, tags: {} }, about = listed().map(aboutCard), p = document.getElementById('movie_player'), m = navigator.mediaSession && navigator.mediaSession.metadata;
    out.cards = about.length;
    out.ids = about.filter(function (o) { return o.id; }).length;
    out.titles = about.filter(function (o) { return o.id && String(o.title).trim(); }).length;
    // short ones never say whose they are
    var long = listed().filter(function (c) { return c.tagName !== 'YTM-SHORTS-LOCKUP-VIEW-MODEL' && !c.querySelector('a[href*="/shorts/"]'); }).map(aboutCard).filter(function (o) { return o.id; });
    out.videos = long.length;
    out.names = long.filter(function (o) { return o.name; }).length;
    out.trial = trialOf;
    out.now = videoNow();
    out.known = Object.keys(known).length;
    out.first = (about.filter(function (o) { return o.id; })[0] || {}).id || '';
    out.chips = chipsOn().length;
    out.ads = [].filter.call(document.querySelectorAll('ytm-promoted-sparkles-web-renderer,ytm-promoted-video-renderer,ad-slot-renderer,ytm-companion-slot,.ad-showing,ytd-ad-slot-renderer'), seen).length;
    out.bar = [].filter.call(document.querySelectorAll('ytm-pivot-bar-renderer'), seen).length;
    out.nag = [].filter.call(document.querySelectorAll('[data-dera-nag]'), seen).length;
    if (p) {
      out.quality = p.getAvailableQualityLevels ? p.getAvailableQualityLevels() : null;
      out.height = playing ? playing.videoHeight : 0;
      out.at = playing ? playing.currentTime : 0;
      out.length = playing && isFinite(playing.duration) ? playing.duration : 0;
      out.named = !!(m && m.title && m.artist);
      out.next = !!(handlers.nexttrack || p.nextVideo);
    }
    out.share = [].filter.call(document.querySelectorAll('button,a,[role="button"]'), function (b) { return SHARE.test((b.getAttribute('aria-label') || b.textContent).trim()); }).length;
    // for repairs: the kinds of parts this page is made of, and the names on its buttons
    [].forEach.call(document.querySelectorAll('*'), function (e) { var t = e.tagName.toLowerCase(); if (/^(ytm-|yt-|chip|c3-)/.test(t)) out.tags[t] = (out.tags[t] || 0) + 1; });
    if (!out.share) out.labels = [].slice.call(document.querySelectorAll('button[aria-label]'), 0, 25).map(function (b) { return b.getAttribute('aria-label').slice(0, 30); });
    if (window.performance && performance.memory) out.heap = Math.round(performance.memory.usedJSHeapSize / 1048576);
    return out;
  }
  /* Would a page that has YouTube already open any video by itself? That would spare loading it all again. Two ways are tried. */
  var trialOf = '', trying = false;
  function trial(what) {
    var way = what.split(' ')[0], id = what.split(' ')[1];
    trialOf = what;
    if (way === 'link') {
      var a = document.createElement('a');
      a.href = '/watch?v=' + id;
      (document.querySelector('ytm-app') || document.body).appendChild(a);
      trying = true;
      a.click();
      trying = false;
      a.remove();
    } else {
      history.pushState({}, '', '/watch?v=' + id);
      window.dispatchEvent(new PopStateEvent('popstate', { state: history.state }));
    }
  }
  /** The phone has a network again. A page that has nothing to show, or a video that stands still, begins anew. */
  function online() {
    if (!youtube || !isTop) return;
    var at = playing ? playing.currentTime : -1;
    setTimeout(function () {
      if (location.pathname === '/watch' ? playing && !playing.paused && playing.currentTime === at || !playing && !videoNow() : listName() && !listed().length) location.reload();
    }, 5000);
  }
  function skip(action, call) {
    var p = document.getElementById('movie_player');
    if (handlers[action]) handlers[action]({ action: action });
    else if (p && p[call]) p[call]();
  }
  define(window, '__deraCmd', { enumerable: false, value: function (name, arg) {
    var answer = orders[name] ? orders[name](arg) : undefined;
    // the video may be inside a frame of another site
    if (/^(play|pause|seek|step|fill|away|pip)$/.test(name)) {
      for (var i = 0; i < window.frames.length; i++) window.frames[i].postMessage({ dera: name, arg: arg }, '*');
    }
    return answer;
  } });
  if (!isTop) window.addEventListener('message', function (e) {
    var d = e.data;
    if (!d || typeof d !== 'object' || !d.dera) return;
    if (e.source === window.parent && /^(play|pause|seek|step|fill|away|pip)$/.test(d.dera)) window.__deraCmd(d.dera, d.arg);
    e.stopImmediatePropagation();
  }, true);
  safely(function () { delete window._dera; });

  /* ---------- YouTube's lists without what the user doesn't want: channels, words, and on the front page what was seen ---------- */
  var CARDS = 'ytm-video-with-context-renderer,ytm-compact-video-renderer,ytm-video-card-renderer,yt-lockup-view-model,ytm-shorts-lockup-view-model';
  var rules = { words: [], names: {}, places: {}, seen: {}, watched: false, any: false }, cleanSoon = 0, fresh = [];
  /** Written alike what is read alike: no vowel signs, one alef, and nothing but letters and digits. */
  function plain(s) {
    return String(s || '').toLowerCase().normalize('NFKC').replace(/[\u064b-\u065f\u0670\u0640]/g, '').replace(/[أإآٱ]/g, 'ا').replace(/ى/g, 'ي').replace(/ة/g, 'ه')
      .replace(/[^\p{L}\p{N}]+/gu, ' ').trim();
  }
  function placeOf(href) { try { return decodeURIComponent(/\/(@[^\/?#]+|channel\/[^\/?#]+|c\/[^\/?#]+)/.exec(href)[1]).toLowerCase(); } catch (e) { return ''; } }
  function idIn(href) { return (/[?&]v=([\w-]{11})/.exec(href || '') || /\/shorts\/([\w-]{11})/.exec(href || '') || [])[1] || ''; }
  function aboutCard(card) {
    var link = card.querySelector('a[href*="/watch?"],a[href*="/shorts/"]'), title = card.querySelector('h3,h4,[class*="headline"],[class*="MetadataViewModelTitle"]');
    var channel = card.querySelector('a[href*="/@"],a[href*="/channel/"],a[href*="/c/"]'), by = card.querySelector('.ytm-badge-and-byline-item-byline,ytm-badge-and-byline-renderer,[class*="metadata-row"],[class*="MetadataRow"]');
    var bar = card.querySelector('[class*="resume-playback-progress"],[class*="WatchedProgressBarSegment"]');
    return { id: idIn(link && link.getAttribute('href')), href: link && link.getAttribute('href') || '', title: (title || card).textContent, name: by ? by.textContent.split(/[•·]/)[0].trim() : '',
      place: channel ? placeOf(channel.getAttribute('href')) : '', part: bar ? parseFloat(bar.style.width) || 0 : 0 };
  }
  function unwanted(card) {
    var o = aboutCard(card), name = plain(o.name);
    if (rules.watched && location.pathname === '/' && (o.part >= 80 || o.id && rules.seen[o.id])) return true;
    if (o.place && rules.places[o.place] || name && rules.names[name]) return true;
    if (!rules.words.length) return false;
    var text = plain(o.title) + ' ' + name;
    return rules.words.some(function (r) { return r.test(text); });
  }
  function cleanCards(cards) {
    var here = rules.any && C.tube && /^\/(watch)?$/.test(location.pathname);
    cards.forEach(function (card) {
      var gone = false;
      if (here) safely(function () { gone = unwanted(card); });
      if (gone !== card.hasAttribute('data-dera-gone')) card.toggleAttribute('data-dera-gone', gone);
    });
  }
  function allCards() { return [].slice.call(document.querySelectorAll(CARDS)); }
  function cleanRules() {
    if (!youtube || !isTop) return;
    var c = C.clean || {}, had = rules.any;
    rules = { words: [], names: {}, places: {}, seen: {}, watched: !!c.watched, any: false };
    (c.hidden || []).forEach(function (x) {
      var n = plain(x.n);
      if (x.k === 'channel') { if (x.h) rules.places[x.h] = 1; if (n) rules.names[n] = 1; }
      // a word stands for itself, also with the article, "and" and the like written onto it in Arabic. Not with every
      // letter that can be: a ball, كرة, is not an idea, فكرة
      else if (n) rules.words.push(new RegExp('(?:^| )(?:' + (ARABIC.test(n) ? 'و?(?:[بكف]?ال|لل)?' : '') + ')' + n + '(?: |$)'));
    });
    (c.seen || []).forEach(function (id) { rules.seen[id] = 1; });
    rules.any = !!(rules.watched || (c.hidden || []).length);
    moved = true;
    if (rules.any || had) cleanCards(allCards());
  }
  function channelOf(link) {
    var id = idIn(link);
    if (!id) return null;
    var card = allCards().filter(function (x) { return aboutCard(x).id === id; })[0], o = card && aboutCard(card);
    return o ? { n: o.name || o.place, h: o.place, t: String(o.title).replace(/\s+/g, ' ').trim().slice(0, 200) } : null;
  }
  if (youtube && isTop) {
    addCss('html[data-dera-app] [data-dera-gone],html[data-dera-app] ytm-rich-item-renderer:has([data-dera-gone]):not(:has(:is(' + CARDS + '):not([data-dera-gone]))){display:none!important}');
    cleanRules();
    // before they are drawn for the first time
    new MutationObserver(function (records) {
      if (!rules.any || !C.tube) return;
      records.forEach(function (r) {
        var inside = r.target.nodeType === 1 && r.target.closest(CARDS);
        if (inside) fresh.push(inside);
        else [].forEach.call(r.addedNodes, function (n) { if (n.nodeType === 1) { if (n.matches(CARDS)) fresh.push(n); fresh.push.apply(fresh, n.querySelectorAll(CARDS)); } });
      });
      if (fresh.length && !cleanSoon) cleanSoon = requestAnimationFrame(function () {
        cleanSoon = 0;
        var now = fresh.filter(function (x, i, all) { return all.indexOf(x) === i; });
        fresh = [];
        cleanCards(now);
      });
    }).observe(document, { childList: true, subtree: true });
    // the page moves on without loading, and fills old cards with new videos
    every(function () { if (rules.any && !away) cleanCards(allCards()); }, 2500);
  }

  /* ---------- the car's screen: small, wide, and slow to the touch. More videos at once, so less has to be moved ---------- */
  function carPage() {
    var root = document.documentElement;
    if (!youtube || !isTop || !root) return;
    var on = !!C.car && !!C.tube;
    root.toggleAttribute('data-dera-car', on);
    if (on && !/^\/(watch|shorts)/.test(location.pathname)) grid();
    setStage(on && location.pathname === '/watch');
  }
  /** Lists with one video as large as the screen get columns. */
  function grid() {
    [].slice.call(document.querySelectorAll('ytm-rich-item-renderer,ytm-video-with-context-renderer'), 0, 12).forEach(function (item) {
      var box = item.parentElement;
      if (box.hasAttribute('data-dera-grid') || item.tagName !== 'YTM-RICH-ITEM-RENDERER' && item.closest('ytm-rich-item-renderer')) return;
      var alike = [].filter.call(box.children, function (x) { return x.tagName === item.tagName; }).length;
      if (alike < 3 || item.getBoundingClientRect().height < innerHeight * .55) return;
      box.style.setProperty('--dera-columns', Math.max(2, Math.round(innerWidth / 240)));
      box.setAttribute('data-dera-grid', item.tagName.toLowerCase());
    });
  }
  /** The front page as a list, for Android Auto's own player. */
  var fed = '';
  function feed() {
    if (location.pathname !== '/' || !C.tube) return;
    var all = [];
    allCards().some(function (card) {
      if (card.hasAttribute('data-dera-gone') || card.tagName === 'YTM-SHORTS-LOCKUP-VIEW-MODEL') return false;
      var o = aboutCard(card), t = String(o.title).replace(/\s+/g, ' ').trim();
      if (o.id && t && t.length < 200 && !all.some(function (x) { return x.i === o.id; })) all.push({ i: o.id, t: t, c: o.name.slice(0, 80) });
      return all.length >= 30;
    });
    var now = all.map(function (x) { return x.i; }).join();
    if (all.length < 4 || now === fed) return;
    fed = now;
    B.feed(JSON.stringify(all));
  }
  /* What YouTube sends says more of a video than its page shows, and in fewer shapes: length, views, age. It is only
     remembered here; which videos there are, and in what order, is for the page to say. */
  var known = Object.create(null), knownCount = 0;
  function said(x) {
    if (!x) return '';
    if (typeof x === 'string') return x;
    return x.simpleText || x.content || (x.runs || []).map(function (r) { return r.text; }).join('') || x.text && said(x.text) || '';
  }
  /** The largest picture of a few sizes that isn't more than a phone is wide. */
  function largest(all) {
    var best = '';
    (all || []).forEach(function (x, i) { if (x && x.url && (!i || (x.width || 0) <= 1300)) best = x.url; });
    return best.indexOf('//') === 0 ? 'https:' + best : best;
  }
  /** Where a name or a face leads, as far as that is a channel. */
  function channelPath(o) {
    var found = '';
    (function look(x, depth) {
      if (!x || typeof x !== 'object' || found || depth > 9) return;
      if (x.browseEndpoint) { var b = x.browseEndpoint; if (b.canonicalBaseUrl) found = b.canonicalBaseUrl; else if (/^UC/.test(b.browseId || '')) found = '/channel/' + b.browseId; return; }
      for (var k in x) look(x[k], depth + 1);
    })(o, 0);
    return found;
  }
  function keep(id, o) {
    if (!/^[\w-]{11}$/.test(id || '') || !o.t) return;
    if (knownCount > 3000) { known = Object.create(null); knownCount = 0; }
    if (!known[id]) knownCount++;
    known[id] = o;
  }
  function badges(o, out) {
    // the marks on a picture lie at different depths; they are few
    for (var k in o) {
      var v = o[k];
      if (!v || typeof v !== 'object') continue;
      if (k === 'thumbnailBadgeViewModel') out.push(v);
      else if (k === 'thumbnailOverlayProgressBarViewModel') out.seen = Math.round(v.startPercent || 0);
      else badges(v, out);
    }
    return out;
  }
  function learnVideo(v) {
    var o = { t: said(v.headline || v.title), c: said(v.shortBylineText || v.longBylineText || v.ownerText), d: said(v.lengthText), m: [said(v.shortViewCountText || v.viewCountText), said(v.publishedTimeText)].filter(Boolean).join(' · ') };
    (v.thumbnailOverlays || []).forEach(function (x) {
      var time = x.thumbnailOverlayTimeStatusRenderer, seen = x.thumbnailOverlayResumePlaybackRenderer;
      if (time) { if (time.style === 'LIVE') o.l = true; else if (!o.d) o.d = said(time.text); }
      if (seen) o.p = Math.round(seen.percentDurationWatched || 0);
    });
    var who = v.channelThumbnail || v.channelThumbnailSupportedRenderers;
    o.u = largest(v.thumbnail && v.thumbnail.thumbnails);
    if (who) { var w = who.channelThumbnailWithLinkRenderer || who; o.a = largest(w.thumbnail && w.thumbnail.thumbnails || w.thumbnails); }
    o.h = channelPath(v.shortBylineText) || channelPath(who);
    keep(v.videoId, o);
  }
  function learnLockup(v) {
    if (v.contentType && !/VIDEO/.test(v.contentType)) return;
    var m = v.metadata && v.metadata.lockupMetadataViewModel || {}, rows = m.metadata && m.metadata.contentMetadataViewModel && m.metadata.contentMetadataViewModel.metadataRows || [], o = { t: said(m.title), c: '', d: '', m: '' }, parts = [];
    rows.forEach(function (r) { (r.metadataParts || []).forEach(function (p) { var s = said(p.text); if (s) parts.push(s); }); });
    o.c = parts[0] || '';
    o.m = parts.slice(1, 3).join(' · ');
    var marks = badges(v.contentImage || {}, []);
    marks.forEach(function (b) {
      if (/LIVE/.test(b.badgeStyle || '')) o.l = true; else if (/^[\d:.\u0660-\u0669]+$/.test(said(b.text))) o.d = said(b.text);
    });
    if (marks.seen) o.p = marks.seen;
    var still = v.contentImage && v.contentImage.thumbnailViewModel;
    o.u = largest(still && still.image && still.image.sources);
    var face = m.image && (m.image.decoratedAvatarViewModel || m.image.avatarStackViewModel), in_ = face && face.avatar && face.avatar.avatarViewModel;
    if (in_) o.a = largest(in_.image && in_.image.sources);
    o.h = channelPath(face) || channelPath(m.metadata);
    keep(v.contentId, o);
  }
  function learn(o) {
    if (!o || typeof o !== 'object' || !C.front || !C.tube || !(o.contents || o.onResponseReceivedActions || o.continuationContents || o.response || Array.isArray(o))) return;
    for (var todo = [o], n = 0; todo.length && n < 150000; n++) {
      var x = todo.pop();
      for (var k in x) {
        var v = x[k];
        if (!v || typeof v !== 'object') continue;
        if (k === 'videoWithContextRenderer' || k === 'compactVideoRenderer' || k === 'videoRenderer') safely(function () { learnVideo(v); });
        else if (k === 'lockupViewModel') safely(function () { learnLockup(v); });
        else if (k !== 'frameworkUpdates' && k !== 'responseContext') todo.push(v);
      }
    }
  }
  if (youtube && isTop) {
    JSON.parse = new Proxy(JSON.parse, { apply: function (f, self, args) { var o = Reflect.apply(f, self, args); if (C.front && C.tube && typeof args[0] === 'string' && args[0].length > 5000) safely(function () { learn(o); }); return o; } });
    Response.prototype.json = new Proxy(Response.prototype.json, { apply: function (f, self, args) { return Reflect.apply(f, self, args).then(function (o) { safely(function () { learn(o); }); return o; }); } });
  }

  /** The length as the page shows it: something of its own that is nothing but a time. */
  function lengthOn(card) {
    var all = card.querySelectorAll('*');
    for (var i = 0; i < all.length; i++) if (!all[i].firstElementChild && /^\s*\d{1,2}(:\d{2}){1,2}\s*$/.test(all[i].textContent)) return all[i].textContent.trim();
    return '';
  }
  /** The name of the list this page is, as the app says it too; '' for a page that is something else. */
  function listName() {
    var p = location.pathname, q = '';
    if (p === '/' || p === '/feed/subscriptions' || p === '/feed/history') return p;
    if (p === '/results') q = (new URLSearchParams(location.search).get('search_query') || '').trim();
    return q ? '/results ' + q : '';
  }
  /** What is on this page now: YouTube keeps places that were left, out of sight. */
  function listed() { return allCards().filter(function (c) { return c.getClientRects().length || c.hasAttribute('data-dera-gone'); }); }
  /** A list for the app's own screen in the car: every video that is there, in its order. */
  var moved = true, lookedAt = 0, shortSince = 0, nudgedAt = 0;
  if (youtube && isTop) new MutationObserver(function () { moved = true; }).observe(document, { childList: true, subtree: true });
  var fronted = '', frontOf = '', frontSince = 0, frontIds = {}, wants = 0, emptySince = 0, emptyTold = '';
  /* A front page without a single video, as YouTube gives it to who isn't signed in: said, so that nobody waits for a list. */
  function nothingThere(name) {
    var there = document.readyState === 'complete' && document.querySelector('ytm-browse,ytm-single-column-browse-results-renderer');
    if (!there || emptyTold === name) { if (!there) emptySince = 0; return; }
    if (!emptySince) emptySince = Date.now();
    if (Date.now() - emptySince < (document.querySelector('ytm-continuation-item-renderer') ? 4000 : 1500)) return;
    emptyTold = name;
    B.frontNone(name);
  }
  function front() {
    var name = C.front && C.tube ? listName() : '';
    // on the phone what was looked for, and the history, have more than videos
    if (!name || !C.car && name !== '/' && name !== '/feed/subscriptions') return;
    // reading it all again is for when something is there that wasn't
    if (name === frontOf && fronted && !moved && Date.now() - lookedAt < 5000) return;
    moved = false;
    lookedAt = Date.now();
    if (name !== frontOf) { frontOf = name; frontSince = Date.now(); fronted = emptyTold = ''; shortSince = nudgedAt = emptySince = 0; } else if (!frontSince) frontSince = Date.now();
    var all = [], got = Object.create(null);
    if (!knownCount && window.ytInitialData) safely(function () { if (typeof ytInitialData === 'string') JSON.parse(ytInitialData); else learn(ytInitialData); });
    listed().forEach(function (card) {
      if (card.hasAttribute('data-dera-gone') || card.tagName === 'YTM-SHORTS-LOCKUP-VIEW-MODEL' || card.querySelector('a[href*="/shorts/"]')) return;
      var o = aboutCard(card), k = known[o.id];
      if (!o.id || got[o.id]) return;
      var t = String(k && k.t || o.title).replace(/\s+/g, ' ').trim();
      if (!t || !k && t.length > 250) return;
      got[o.id] = 1;
      var v = { i: o.id, t: t.slice(0, 200), c: (k && k.c || o.name).slice(0, 80) };
      var length = k ? k.d : lengthOn(card), mix = k ? null : /[?&]list=([\w-]+)/.exec(o.href);
      if (mix) v.x = mix[1];
      if (length) v.d = length;
      if (k && k.m) v.m = k.m.slice(0, 80);
      if (k && k.l) v.l = true;
      if (k && k.p || o.part) v.p = Math.round(k && k.p || o.part);
      if (!C.car) {
        var face = k && k.a || faceOn(card), path = k && k.h || o.place && '/' + o.place;
        if (face) v.a = face.slice(0, 400);
        if (path) v.h = path.slice(0, 120);
        if (k && k.u) v.u = k.u.slice(0, 500);
      }
      all.push(v);
    });
    if (all.length) { emptySince = 0; emptyTold = ''; } else safely(function () { nothingThere(name); });
    // YouTube begins with two or three, and brings the rest once its end is in sight. The list waits for a screenful of them.
    if (all.length < 8 && document.querySelector('ytm-continuation-item-renderer')) {
      if (!shortSince) shortSince = Date.now();
      if (Date.now() - shortSince < 8000) {
        if (Date.now() - nudgedAt > 2500) { nudgedAt = Date.now(); more(); }
        // ... but not where nothing at all is on the screen until then
        if (!C.bare || all.length < 2 || fronted) return;
      }
    }
    if (!all.length) return;
    if (all.length >= 8 || !C.bare) shortSince = 0;
    var ids = {}, same = 0, now = JSON.stringify(all);
    all.forEach(function (x) { ids[x.i] = 1; if (frontIds[x.i]) same++; });
    // the address changes before the page does: until then these are still the videos of the last place
    if (!fronted && same > all.length * .7 && Date.now() - frontSince < 5000) return;
    if (now === fronted) return;
    fronted = now;
    frontIds = ids;
    B.front(name, now);
  }
  function faceOn(card) {
    var i = card.querySelector('ytm-channel-thumbnail-with-link-renderer img,[class*="channel-thumbnail"] img,yt-avatar-shape img,yt-decorated-avatar-view-model img');
    return i && /^https:/.test(i.src) ? i.src : '';
  }
  /* The filters over the front page: their words, and which is chosen. */
  var chipped = '';
  function chipsOn() {
    var all = [].slice.call(document.querySelectorAll('ytm-chip-cloud-chip-renderer,ytm-feed-filter-chip-bar-renderer [role="tab"],chip-bar-view-model [role="tab"],chip-bar-view-model chip-shape'));
    // one may lie in another
    return all.filter(function (c) { return c.getClientRects().length && c.textContent.trim() && !all.some(function (x) { return x !== c && c.contains(x); }); });
  }
  function chips() {
    if (C.car || !C.front || !C.tube || location.pathname !== '/') return;
    var now = JSON.stringify(chipsOn().slice(0, 30).map(function (c) {
      var on = c.closest('[aria-selected="true"],[selected],.selected,[class*="selected" i]') || c.querySelector('[aria-selected="true"]');
      return { t: c.textContent.replace(/\s+/g, ' ').trim().slice(0, 40), on: !!on };
    }));
    if (now === chipped) return;
    chipped = now;
    B.chips(now);
  }
  /** Another filter: the same page, with other videos. */
  function chip(i) {
    var c = chipsOn()[i];
    if (!c) return false;
    window.scrollTo(0, 0);
    frontSince = Date.now();
    fronted = '';
    (c.querySelector('button,a,[role="tab"]') || c).click();
    return true;
  }
  /** The end of the page brings more of it. It is out of sight, so it may jump. */
  function more() {
    var name = listName(), had = listed().length, turn = ++wants, tries = 0;
    if (!name) return;
    (function again() {
      if (turn !== wants || listName() !== name) return;
      if (listed().length > had) { safely(front); return; }
      if (++tries > 20) return;
      // one that is at its end already has to come there anew
      if (tries % 5 === 0) window.scrollBy(0, -innerHeight);
      else window.scrollTo(0, document.documentElement.scrollHeight);
      setTimeout(again, 500);
    })();
  }

  /** What YouTube puts under a video, for the strip over it in the car. */
  var toldRelated = '';
  function related() {
    if (location.pathname !== '/watch' || !C.car) return;
    var all = [], own = watchId() || videoNow();
    allCards().some(function (card) {
      if (card.hasAttribute('data-dera-gone') || card.tagName === 'YTM-SHORTS-LOCKUP-VIEW-MODEL') return false;
      var o = aboutCard(card), t = String(o.title).replace(/\s+/g, ' ').trim();
      if (o.id && o.id !== own && t && !all.some(function (x) { return x.i === o.id; })) all.push({ i: o.id, t: t.slice(0, 160) });
      return all.length >= 24;
    });
    var now = own + all.map(function (x) { return x.i; }).join();
    if (now === toldRelated) return;
    toldRelated = now;
    B.related(JSON.stringify(all));
  }
  /** One of them. The page goes there itself, which is quicker than loading it anew. */
  function choose(id) {
    var card = listed().filter(function (c) { return aboutCard(c).id === id; })[0], a = card && card.querySelector('a[href*="/watch?"]');
    if (!a) return false;
    a.click();
    setTimeout(function () { if (location.search.indexOf(id) < 0) location.assign('/watch?v=' + id); }, 1500);
    return true;
  }
  if (youtube && isTop) {
    addCss('html[data-dera-car] *{backdrop-filter:none!important}html[data-dera-car] [class*="cinematic" i]{display:none!important}'
      + '[data-dera-grid]:not([hidden],[style*="display: none"]){display:grid!important;grid-template-columns:repeat(var(--dera-columns,3),minmax(0,1fr))!important;gap:16px 12px!important;padding:8px 10px!important}'
      + '[data-dera-grid]>*{grid-column:1/-1!important}[data-dera-grid="ytm-rich-item-renderer"]>ytm-rich-item-renderer,[data-dera-grid="ytm-video-with-context-renderer"]>ytm-video-with-context-renderer{grid-column:auto!important;width:auto!important;max-width:none!important;min-width:0!important;margin:0!important;padding:0!important}');
    var carAt = '';
    // a video has to have the screen at once, not at the next look around
    every(function () { if (C.car && carAt !== location.pathname) { carAt = location.pathname; safely(carPage); } }, 250);
    every(function () { if (C.car) safely(carPage); safely(feed); safely(related); }, 1500);
    every(function () { safely(front); safely(chips); }, 600);
    safely(carPage);
    if (C.pick) (function () {
      var since = Date.now(), look = setInterval(function () {
        var id = '';
        allCards().some(function (c) { return c.tagName !== 'YTM-SHORTS-LOCKUP-VIEW-MODEL' && !c.querySelector('a[href*="/shorts/"]') && (id = aboutCard(c).id); });
        if (!id && Date.now() - since < 25000) return;
        clearInterval(look);
        B.picked(id);
      }, 400);
    })();
  }

  /* ---------- videos in lists that start by themselves: refused like a browser does that allows none. Always while something else plays ---------- */
  var preview = function () { return false; };
  function stopPreviews() { [].forEach.call(document.querySelectorAll('video'), function (v) { if (!v.paused && preview(v)) v.pause(); }); }
  if (youtube && isTop) {
    var clickedAt = 0;
    window.addEventListener('click', function () { clickedAt = Date.now(); }, true);
    preview = function (m) {
      return C.tube && (C.noPreviews || C.busy) && (m.muted || !m.volume) && !/^\/(watch|shorts|live|clip|embed)/.test(location.pathname) && Date.now() - clickedAt > 3000;
    };
    HTMLMediaElement.prototype.play = new Proxy(HTMLMediaElement.prototype.play, {
      apply: function (f, self, args) { if (!preview(self)) return Reflect.apply(f, self, args);
        // not at once: a player that tries again as soon as it is refused would never let go of the page
        return new Promise(function (yes, no) { setTimeout(function () { no(new DOMException('play() can only be initiated by a user gesture.', 'NotAllowedError')); }, 250); });
      }
    });
    ['play', 'playing', 'timeupdate'].forEach(function (t) { document.addEventListener(t, function (e) { if (!e.target.paused && preview(e.target)) e.target.pause(); }, true); });
  }

  /* ---------- people's voices without the music ---------- */
  /*voice.js*/
  var voiced = null;
  if (youtube && isTop && typeof voiceOnly === 'function') safely(function () { voiced = voiceOnly(); });

  /* ---------- kinds of video this phone has no chip for, and of sound that can't be opened on the way: YouTube then sends others ---------- */
  if (youtube && (C.slow && C.slow.length || voiced)) safely(function () {
    var chips = C.slow && C.slow.length ? new RegExp('video/.*(' + C.slow.join('|') + ')', 'i') : /^$/, slow = { test: function (type) {
      return chips.test(type) || !!(voiced && C.voice) && /^audio\/(mp4|.*(mp4a|ac-3|ec-3))/i.test(type);
    } };
    var refuse = function (o, name, no) {
      if (o && o[name]) o[name] = new Proxy(o[name], { apply: function (f, self, args) { return slow.test(args[0]) ? no : Reflect.apply(f, self, args); } });
    };
    refuse(window.MediaSource, 'isTypeSupported', false);
    refuse(window.ManagedMediaSource, 'isTypeSupported', false);
    refuse(HTMLMediaElement.prototype, 'canPlayType', '');
    var ask = window.MediaCapabilities && MediaCapabilities.prototype;
    if (ask) ask.decodingInfo = new Proxy(ask.decodingInfo, {
      apply: function (f, self, args) {
        var v = args[0] && args[0].video, a = args[0] && args[0].audio;
        return v && slow.test(v.contentType) || a && slow.test(a.contentType) ? Promise.resolve({ supported: false, smooth: false, powerEfficient: false }) : Reflect.apply(f, self, args);
      }
    });
  });

  /* ---------- YouTube as an app of its own ----------
     The app has a bar with YouTube's places, so the one of the page goes. A press on ours is passed on to it, because the
     page can go there without loading everything again. */
  var PLACES = { '/': ['FEwhat_to_watch', 'pivot-w2w'], '/shorts': ['FEshorts', 'pivot-shorts'], '/feed/subscriptions': ['FEsubscriptions', 'pivot-subs'], '/feed/library': ['FElibrary', 'pivot-library'] };
  function asApp() {
    if (!youtube || !isTop || !document.documentElement) return;
    document.documentElement.toggleAttribute('data-dera-app', !!C.tube);
    var listen = !!C.tube && !!C.soundOnly && location.pathname === '/watch', id = listen ? watchId() : '';
    document.documentElement.toggleAttribute('data-dera-listen', listen);
    if (/^[\w-]{11}$/.test(id)) document.documentElement.style.setProperty('--dera-still', 'url("https://i.ytimg.com/vi/' + id + '/hqdefault.jpg")');
    document.documentElement.toggleAttribute('data-dera-noshorts', !!C.tube && !!C.noShorts);
    keepCss();
  }
  function go(path) {
    if (!youtube || !isTop || !PLACES[path]) return false;
    var before = location.href, here = path === '/' ? location.pathname === '/' : location.pathname.indexOf(path) === 0;
    if (here) {
      // there already: up first, then afresh
      if (window.scrollY > 200) window.scrollTo({ top: 0, behavior: 'smooth' }); else location.reload();
      return true;
    }
    var p = PLACES[path], item = document.querySelector('ytm-pivot-bar-renderer [tab-identifier="' + p[0] + '"],ytm-pivot-bar-renderer .' + p[1] + ',ytm-pivot-bar-renderer a[href="' + path + '"]');
    if (item) (item.querySelector('.pivot-bar-item-tab,[role="tab"],a,button') || item).click();
    setTimeout(function () { if (location.href === before) location.assign(path); }, item ? 1500 : 0);
    return true;
  }
  if (youtube && isTop) {
    var tinted = '';
    var tint = function () {
      if (!document.body) return;
      var c = '', all = [document.body, document.documentElement, document.querySelector('ytm-app')];
      // Shorts are on black in any theme
      if (/^\/shorts/.test(location.pathname)) c = 'rgb(0,0,0)';
      for (var i = 0; i < all.length && !c; i++) if (all[i]) { c = getComputedStyle(all[i]).backgroundColor; if (!/^rgb\(/.test(c)) c = ''; }
      if (!c || c === tinted) return;
      tinted = c;
      B.tint('#' + c.match(/\d+/g).slice(0, 3).map(function (n) { return ('0' + (+n).toString(16)).slice(-2); }).join(''));
    };
    /* While a video is open the bar is away. Any swipe up or down the page brings it; it goes again once the page is back
       at the video and left alone. */
    var barOn = false, fromY = 0, swipedAt = 0;
    var bar = function (now) {
      if (now === barOn) return;
      barOn = now;
      B.bar(now);
    };
    window.addEventListener('touchstart', function (e) { fromY = e.touches[0].clientY; swipedAt = Date.now(); }, { capture: true, passive: true });
    window.addEventListener('touchmove', function (e) {
      swipedAt = Date.now();
      if (C.tube && location.pathname === '/watch' && !document.fullscreenElement && Math.abs(e.touches[0].clientY - fromY) > 24) bar(true);
    }, { capture: true, passive: true });
    var barRests = function () {
      if (location.pathname !== '/watch' || window.scrollY < 10 && Date.now() - swipedAt > 4000 && playing && !playing.paused) bar(false);
    };
    /* Where the video is, for the finger that pulls it down. */
    var placed = '';
    var place = function () {
      var v = C.tube && location.pathname === '/watch' && !document.fullscreenElement ? pageVideo() : null, r = v && pictureBox(v);
      var top = r ? Math.max(0, r.top) / innerWidth : 0, bottom = r ? r.bottom / innerWidth : 0;
      if (placed === (placed = top.toFixed(3) + ' ' + bottom.toFixed(3))) return;
      B.player(top, bottom);
    };
    window.addEventListener('touchstart', place, { capture: true, passive: true });
    window.addEventListener('dera-place', place);
    /* "Share" is the app's: under a video and beside a short it is found by its words, and wherever else YouTube asks the browser for it. */
    function share(address, title) { B.share(String(address).slice(0, 2000), String(title || '').replace(/ - YouTube$/, '').trim().slice(0, 300)); }
    window.addEventListener('click', function (e) {
      var b = !C.car && !away && /^\/(watch$|shorts\/)/.test(location.pathname) && e.target.closest && e.target.closest('button,a,[role="button"]');
      if (!b || !SHARE.test((b.getAttribute('aria-label') || b.textContent).trim())) return;
      // what is in a menu or a list is about another video than the page's
      if (b.closest('ytm-menu-item,ytm-menu-popup-renderer,[class*="bottom-sheet"],[role="dialog"],[role="menu"],ytm-backstage-post-renderer,' + CARDS)) return;
      e.preventDefault();
      e.stopImmediatePropagation();
      share(location.href, document.title);
    }, true);
    if (!navigator.share) safely(function () {
      Object.defineProperty(navigator, 'canShare', { configurable: true, value: function canShare(d) { return !!d && !d.files && !!(d.url || d.text); } });
      Object.defineProperty(navigator, 'share', { configurable: true, value: function share_(d) {
        if (!navigator.canShare(d)) return Promise.reject(new TypeError('Nothing to share'));
        var url = d.url || (/https:\/\/\S+/.exec(d.text) || [location.href])[0];
        share(new URL(url, location.href).href, d.title || (idIn(url) && idIn(url) === idIn(location.href) ? document.title : ''));
        return Promise.resolve();
      } });
    });
    /* A video opens on a page of its own, over the list it was chosen from, which stays as it is; and what isn't a video opens
       over the video's page. Only from one video to the next a page goes on by itself. */
    window.addEventListener('click', function (e) {
      if (!C.tube || away || trying || !e.target.closest) return;
      var a = e.target.closest('a[href]'), b = e.target.closest('button,[role="button"],ytm-menu,ytm-menu-renderer'), card = e.target.closest(CARDS), here = location.pathname === '/watch', u, o;
      if (b && (!a || a.contains(b))) return;
      o = card ? aboutCard(card) : { id: '' };
      if (a) u = new URL(a.href, location.href);
      // all of a card is for its video, as far as nothing else of it is pressed
      else if (o.id && !here && !card.querySelector('a[href*="/shorts/"]')) u = new URL('/watch?v=' + o.id, location.href);
      if (!u || u.host !== location.host) return;
      if (u.pathname === '/watch' ? here && !C.mini : !here || !/^\/(@|channel\/|c\/|user\/|playlist|hashtag\/|results|feed\/)/.test(u.pathname)) return;
      e.preventDefault();
      e.stopImmediatePropagation();
      if (u.pathname !== '/watch') B.leave(u.href);
      else {
        var k = known[o.id] || {}, same = o.id && o.id === idIn(u.href), t = String(k.t || o.title || '').replace(/\s+/g, ' ').trim();
        B.watch(u.href, same && t.length <= 200 ? t : '', same ? String(k.c || o.name).slice(0, 80) : '');
      }
    }, true);
    /* Whether a finger that goes down may pull the list: it is at its top, and nothing with a place of its own is under the finger. */
    window.addEventListener('touchstart', function (e) {
      var top = C.tube && window.scrollY < 2 && e.touches.length === 1 && !document.fullscreenElement;
      for (var n = e.target; top && n && n.nodeType === 1 && n !== document.body; n = n.parentElement) {
        if (n.scrollTop > 0 || /fixed|sticky/.test(getComputedStyle(n).position) || n.getAttribute('role') === 'dialog') top = false;
      }
      B.touched(!!top);
    }, { capture: true, passive: true });
    /* A video opened by its address starts without sound on YouTube's page, until it is touched. It was asked for already. */
    if (C.tube && location.pathname === '/watch') {
      var arrived = Date.now();
      document.addEventListener('playing', function heard(e) {
        var p = document.getElementById('movie_player');
        if (Date.now() - arrived > 15000 || touchedAt) return document.removeEventListener('playing', heard, true);
        if (!e.target.muted || !p || !p.contains(e.target)) return;
        document.removeEventListener('playing', heard, true);
        if (p.unMute) p.unMute();
        e.target.muted = false;
      }, true);
    }
    /* "Open App": this is the app. Found by its words, and hidden with the frame around them, but never with another button. */
    var NAG = /^(open app|open in app|get app|فتح التطبيق|استخدام التطبيق|الفتح في التطبيق)$/i;
    var nag = function () {
      var top = document.querySelector('ytm-mobile-topbar-renderer') || document.querySelector('header');
      if (!top) return;
      [].forEach.call(top.querySelectorAll('[data-dera-nag]'), function (e) { if (!NAG.test(e.textContent.trim())) e.removeAttribute('data-dera-nag'); });
      [].forEach.call(top.querySelectorAll('*'), function (e) {
        if (e.children.length || !NAG.test(e.textContent.trim()) || e.closest('[data-dera-nag]')) return;
        var own = e.closest('a,button') || e;
        while (own.parentElement && own.parentElement !== top && own.parentElement.textContent.trim() === e.textContent.trim()
          && [].every.call(own.parentElement.querySelectorAll('a,button'), function (b) { return own.contains(b) || b.contains(own); })) own = own.parentElement;
        own.setAttribute('data-dera-nag', '');
      });
    };
    // the web view turns whatever is touched blue, and what lies behind a menu is as large as the screen. YouTube shows touches itself
    addCss('html[data-dera-app] *{-webkit-tap-highlight-color:transparent!important}');
    // listened to: the picture is moved out of its frame, and what lies behind it is the still of the video
    addCss('html[data-dera-listen] #movie_player video{object-fit:cover!important;object-position:-10000px 0!important;background:#000 var(--dera-still) center/cover no-repeat!important}');
    addCss('html[data-dera-app] ytm-pivot-bar-renderer,html[data-dera-app] [data-dera-nag]{display:none!important}'
      + ['ytm-reel-shelf-renderer', 'ytm-shorts-lockup-view-model', 'grid-shelf-view-model:has(ytm-shorts-lockup-view-model)', 'ytm-rich-section-renderer:has(ytm-shorts-lockup-view-model,ytm-reel-shelf-renderer)', 'ytm-item-section-renderer:has(>lazy-list>ytm-reel-shelf-renderer:only-child)',
        'ytm-video-with-context-renderer:has(a[href^="/shorts"])', 'yt-lockup-view-model:has(a[href^="/shorts"])'].map(function (q) { return 'html[data-dera-noshorts] ' + q; }).join(',') + '{display:none!important}');
    asApp();
    document.addEventListener('DOMContentLoaded', function () { asApp(); tint(); nag(); });
    if (C.alone) {
      safely(function () { setAlone(true); });
      // the page may not have begun at all
      new MutationObserver(function (r, me) { if (document.documentElement) { me.disconnect(); if (alone) markAlone(); } }).observe(document, { childList: true });
    }
    every(function () { if (!away) { tint(); asApp(); nag(); barRests(); } place(); }, 1000);
    // turning the phone during a video. The browser allows full screen without a touch only at this moment.
    if (screen.orientation) screen.orientation.addEventListener('change', function () {
      if (away || !C.tube || location.pathname !== '/watch') return;
      if (/landscape/.test(screen.orientation.type)) {
        var b = document.querySelector('#player-control-container .fullscreen-icon') || document.querySelector('.fullscreen-icon');
        if (b && !document.fullscreenElement && playing && !playing.paused) b.click();
      } else if (document.fullscreenElement) document.exitFullscreen();
    });
  }

  if (!C.on) return;
  safely(function () { addCss(C.css); });
  // YouTube has its own rules, and its page changes too much to scan
  if (!youtube) watchNames();
  define(Navigator.prototype, 'globalPrivacyControl', { get: function () { return true; } });
  safely(fingerprint);
  if (youtube) safely(youtubeAds);
})();
