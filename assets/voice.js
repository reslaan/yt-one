/* People's voices without the music. The page hands the player's sound to the browser seconds before it is heard; here it
   makes a stop on the way: opened, sent to the app (Voices.java), closed again and handed over with the same times. So
   nothing touches the sound while it plays, and it can't come late. Any failure hands over the sound as it was.
   The networks do better, and spend less on every second, with long pieces and with a moment of what follows. YouTube
   hands over small ones. So while enough is waiting to be played, small ones are held until they make a long one, and
   the page is told of them as if the browser had them already.
   Goes into shield.js, which gives C, B and define. */
function voiceOnly() {
  var SB = window.SourceBuffer && SourceBuffer.prototype, MS = window.MediaSource && MediaSource.prototype;
  if (!SB || !window.AudioDecoder || !window.AudioEncoder) return null;
  var native = {
    append: SB.appendBuffer, abort: SB.abort, remove: SB.remove, type: SB.changeType, add: MS.addSourceBuffer, end: MS.endOfStream, drop: MS.removeSourceBuffer,
    updating: Object.getOwnPropertyDescriptor(SB, 'updating').get, buffered: Object.getOwnPropertyDescriptor(SB, 'buffered').get
  };
  var STEP = 960, FIRST = 2000, PIECE = 5000, AHEAD = 400, SOON = 1000, CALM = 8, EASE = 7, IDLE = 350, streams = new WeakMap(), count = 0, waiting = {}, voicedAt = 0;

  function refuse() { return new DOMException('The SourceBuffer is still processing.', 'InvalidStateError'); }
  function join(list) {
    var size = 0, at = 0, i;
    for (i = 0; i < list.length; i++) size += list[i].length;
    var all = new Uint8Array(size);
    for (i = 0; i < list.length; i++) { all.set(list[i], at); at += list[i].length; }
    return all;
  }
  function within(promise, ms, what) {
    return new Promise(function (yes, no) {
      var t = setTimeout(function () { no(new Error(what + ' took too long')); }, ms);
      promise.then(function (v) { clearTimeout(t); yes(v); }, function (e) { clearTimeout(t); no(e); });
    });
  }

  /* ---------- WebM: a tree of parts, each with a name, a length and what is in it ---------- */
  var EBML = 0x1A45DFA3, SEGMENT = 0x18538067, TRACKS = 0x1654AE6B, CLUSTER = 0x1F43B675, TIME = 0xE7, SIMPLE = 0xA3, GROUP = 0xA0, BLOCK = 0xA1;
  function part(d, at) {
    var i = at, first = d[i], n = first ? Math.clz32(first) - 23 : 0, k, id = 0, size = 0, lost = true;
    if (first === undefined) return null;
    if (n < 1 || n > 4) throw new Error('not webm');
    if (i + n >= d.length) return null;
    for (k = 0; k < n; k++) id = id * 256 + d[i++];
    first = d[i];
    n = first ? Math.clz32(first) - 23 : 9;
    if (n > 8) throw new Error('not webm');
    if (i + n > d.length) return null;
    size = first & (255 >> n);
    lost = size === (255 >> n);
    for (k = 1; k < n; k++) { size = size * 256 + d[i + k]; lost = lost && d[i + k] === 255; }
    i += n;
    return { id: id, from: at, body: i, size: lost ? Infinity : size, end: i + (lost ? Infinity : size) };
  }
  function find(d, from, end, path, seen) {
    for (var p; from < end && (p = part(d, from)); from = p.end) if (p.id === path[0]) {
      if (path.length === 1) seen(d.subarray(p.body, p.end)); else find(d, p.body, p.end, path.slice(1), seen);
    }
  }
  /** What the tracks say: how many channels of Opus, or 0 for what is better left alone. */
  function channels(d, p) {
    var codec = '', ch = 2, bad = false;
    find(d, p.body, p.end, [0xAE, 0x86], function (x) { codec += String.fromCharCode.apply(null, x); });
    find(d, p.body, p.end, [0xAE, 0xE1, 0x9F], function (x) { ch = x[x.length - 1]; });
    find(d, p.body, p.end, [0xAE, 0x6D80], function () { bad = true; });
    return codec === 'A_OPUS' && ch <= 2 && !bad ? ch : 0;
  }
  function number(v) { return [v >>> 24, v >>> 16 & 255, v >>> 8 & 255, v & 255]; }
  function cluster(track, packets) {
    var base = packets[0].t, list = [], size = 0;
    packets.forEach(function (p) {
      var rel = p.t - base, n = p.d.length + 4;
      list.push(new Uint8Array([SIMPLE, 0x10 | n >>> 24].concat(number(n).slice(1), [0x80 | track, rel >> 8 & 255, rel & 255, 0x80])), p.d);
      size += n + 5;
    });
    var high = Math.floor(base / 4294967296), time = [TIME, 0x88].concat(number(high), number(base % 4294967296));
    size += time.length;
    return join([new Uint8Array([0x1F, 0x43, 0xB6, 0x75, 0x10 | size >>> 24].concat(number(size).slice(1), time))].concat(list));
  }
  /** Samples in a packet of Opus, from its first byte. */
  function samples(d) {
    var c = d[0] >> 3, one = c < 12 ? [480, 960, 1920, 2880][c & 3] : c < 16 ? [480, 960][c & 1] : [120, 240, 480, 960][c & 3], n = d[0] & 3;
    return one * (n === 0 ? 1 : n < 3 ? 2 : d[1] & 63);
  }

  /* ---------- the sound of one player ---------- */
  function Stream(sb, type, ms) {
    var s = this;
    s.sb = sb; s.ms = ms;
    s.id = ++count;
    s.raw = !/^audio\/webm.*opus/i.test(type);
    s.busy = false; s.turn = 0; s.piece = 0; s.inside = false; s.skip = 0;
    // what the page handed over and the browser doesn't have yet. A new age begins when none of it is wanted any more
    s.held = []; s.age = 0; s.jobs = 0; s.line = Promise.resolve(); s.idle = 0;
    s.next = -1;
    s.fresh();
    // what the browser tells about our own steps isn't for the page
    ['updatestart', 'update', 'updateend', 'abort', 'error'].forEach(function (name) {
      sb.addEventListener(name, function (e) {
        if (!e.isTrusted || !s.inside && !s.skip) return;
        e.stopImmediatePropagation();
        if (s.skip) { if (name === 'updateend') s.skip--; return; }
        if (name === 'updateend' && s.landed) { var f = s.landed; s.landed = null; f(); }
      });
    });
  }
  /** The next bytes begin with a part of their own. */
  Stream.prototype.fresh = function () { this.rest = new Uint8Array(0); this.time = 0; this.track = 1; };
  Stream.prototype.drop = function () {
    this.held = [];
    this.age++;
    this.next = -1;
    this.close();
    // nobody waits for what was asked about it
    if (this.broken) this.broken(new Error('left'));
    for (var k in waiting) if (k.indexOf(this.id + ':') === 0) waiting[k](false);
  };
  Stream.prototype.close = function () {
    [this.decoder, this.encoder].forEach(function (c) { try { if (c && c.state !== 'closed') c.close(); } catch (e) {} });
    this.decoder = this.encoder = null;
  };
  Stream.prototype.tell = function (name) { this.sb.dispatchEvent(new Event(name)); };
  /** Work on this sound, one after another. */
  Stream.prototype.after = function (job) {
    var s = this;
    s.jobs++;
    var end = s.line.then(job);
    s.line = end.then(function () { s.jobs--; }, function () { s.jobs--; });
    return end;
  };
  Stream.prototype.player = function () {
    var url = urls.get(this.ms), s = this;
    if (s.v && s.v.isConnected && s.v.src === url) return s.v;
    s.v = null;
    document.querySelectorAll('video,audio').forEach(function (v) { if (url && v.src === url) s.v = v; });
    return s.v;
  };
  function due(p) { return p.t + p.n / 48; }
  /** How many seconds can be played until what is held is needed; below nothing when it isn't what will be played next. */
  Stream.prototype.margin = function () {
    var v = this.player(), r, from = this.held.length ? this.held[0].t / 1000 : this.next / 1000;
    if (!v) return 0;
    try { r = native.buffered.call(this.sb); } catch (e) { return 0; }
    for (var i = 0; i < r.length; i++) if (Math.abs(r.end(i) - from) < 0.1 && v.currentTime >= r.start(i) - 0.5 && v.currentTime <= r.end(i) + 0.1) return r.end(i) - v.currentTime;
    var last = this.held[this.held.length - 1];
    return last && v.currentTime >= from - 0.5 && v.currentTime <= due(last) / 1000 ? 0 : -1;
  };

  /** Cuts what came into parts for the browser as they are, and packets of sound. What is not whole yet waits. */
  Stream.prototype.read = function (data) {
    var s = this, d = s.rest.length ? join([s.rest, data]) : data, at = 0, out = [], p;
    function as(from, to) { out.push({ raw: d.slice(from, to) }); }
    function block(from, to) {
      var last = out[out.length - 1];
      if (d[from + 3] & 6) throw new Error('laced');
      if (!last || !last.packets) out.push(last = { packets: [] });
      s.track = d[from] & 127;
      var b = d.slice(from + 4, to);
      last.packets.push({ t: s.time + ((d[from + 1] << 24 >> 16) | d[from + 2]), d: b, n: samples(b) });
    }
    while (at < d.length && (p = part(d, at))) {
      if (p.id === SEGMENT) { as(at, p.body); at = p.body; continue; }
      if (p.id === CLUSTER || p.id === GROUP && s.channels) { at = p.body; continue; }
      if (p.end > d.length) break;
      if (p.id === EBML) as(at, p.end);
      else if (p.id === TIME) { s.time = 0; for (var i = p.body; i < p.end; i++) s.time = s.time * 256 + d[i]; }
      else if (p.id === SIMPLE || p.id === BLOCK) block(p.body, p.end);
      else if (p.id === TRACKS) { s.channels = channels(d, p); if (!s.channels) throw new Error('other sound'); as(at, p.end); }
      else if (p.id > 0xFFFFFF) as(at, p.end);
      at = p.end;
    }
    s.rest = d.slice(at);
    return out;
  };

  /** One of the browser's own steps, and its end. The page may be at one of its own, or stop ours, which then comes again. */
  Stream.prototype.step = function (act, age) {
    var s = this;
    return new Promise(function (yes, no) {
      var tries = 0;
      (function now() {
        if (s.age !== age) return no(new Error('left'));
        if (native.updating.call(s.sb)) return s.sb.addEventListener('updateend', now, { once: true });
        s.inside = true;
        s.landed = function (stopped) { s.inside = false; if (stopped) setTimeout(now, 0); else yes(); };
        try { act(); } catch (e) {
          s.inside = false; s.landed = null;
          if (e.name === 'QuotaExceededError' && ++tries < 60) setTimeout(now, 1000); else no(e);
        }
      })();
    });
  };
  Stream.prototype.give = function (bytes, age) {
    var sb = this.sb;
    return this.step(function () { native.append.call(sb, bytes); }, age);
  };

  /** Opens the packets that aren't yet; each stays with its sound. */
  Stream.prototype.open = function (packets) {
    var s = this, ch = s.channels, all = 0, got = 0, at = 0;
    packets = packets.filter(function (p) { return !p.x; });
    if (!packets.length) return Promise.resolve();
    if (!s.decoder) {
      s.decoder = new AudioDecoder({ output: function (a) { s.opened(a); }, error: function (e) { s.broken(e); } });
      s.decoder.configure({ codec: 'opus', sampleRate: 48000, numberOfChannels: ch });
    }
    packets.forEach(function (p) { all += p.n; });
    var planes = [new Float32Array(all)];
    if (ch > 1) planes.push(new Float32Array(all));
    return within(new Promise(function (yes, no) {
      s.broken = no;
      s.opened = function (a) {
        var n = Math.min(a.numberOfFrames, all - got);
        for (var c = 0; c < ch && n; c++) a.copyTo(planes[c].subarray(got, got + n), { planeIndex: c, format: 'f32-planar', frameCount: n });
        a.close();
        got += n;
        if (got < all) return;
        packets.forEach(function (p) { p.x = planes.map(function (x) { return x.subarray(at, at + p.n); }); at += p.n; });
        yes();
      };
      packets.forEach(function (p) { s.decoder.decode(new EncodedAudioChunk({ type: 'key', timestamp: p.t * 1000, data: p.d })); });
    }), 8000, 'opening');
  };

  Stream.prototype.shut = function (sound, from) {
    var s = this, ch = s.channels, n = sound.length / 2, want = n / STEP, out = [];
    if (!s.encoder) {
      s.encoder = new AudioEncoder({ output: function (c) { s.packed(c); }, error: function (e) { s.broken(e); } });
      s.encoder.configure({ codec: 'opus', sampleRate: 48000, numberOfChannels: ch, bitrate: ch > 1 ? 144000 : 80000, opus: { frameDuration: 20000 } });
    }
    return within(new Promise(function (yes, no) {
      s.broken = no;
      s.packed = function (c) {
        var d = new Uint8Array(c.byteLength);
        c.copyTo(d);
        out.push(d);
        if (out.length === want) yes(out);
      };
      for (var k = 0; k < want; k++) {
        var x = new Float32Array(STEP * ch);
        for (var i = 0, o = k * STEP * 2; i < STEP; i++, o += 2) {
          if (ch > 1) { x[i] = sound[o] / 32768; x[STEP + i] = sound[o + 1] / 32768; } else x[i] = (sound[o] + sound[o + 1]) / 65536;
        }
        var a = new AudioData({ format: 'f32-planar', sampleRate: 48000, numberOfFrames: STEP, numberOfChannels: ch, timestamp: (from + k * 20) * 1000, data: x });
        s.encoder.encode(a);
        a.close();
      }
    }), 8000, 'closing');
  };

  /** To the app and back. */
  Stream.prototype.voices = function (packets, goesOn, after, hurry) {
    var s = this, n = 0, o = 0, x, key;
    packets.forEach(function (p) { n += p.n; });
    x = new Int16Array(2 * n);
    packets.forEach(function (p) {
      for (var l = p.x[0], r = p.x[1] || l, i = 0; i < p.n; i++) {
        x[o++] = Math.max(-32768, Math.min(32767, Math.round(l[i] * 32768)));
        x[o++] = Math.max(-32768, Math.min(32767, Math.round(r[i] * 32768)));
      }
    });
    key = s.id + ':' + (++s.piece);
    return within(new Promise(function (yes, no) {
      waiting[key] = function (ok) {
        delete waiting[key];
        var back = ok ? B.voiced(key) : '';
        if (!back) return no(new Error('the app could not'));
        var d = pack.from(back);
        yes(new Int16Array(d.buffer, 0, d.length >> 1));
      };
      B.voice(key, goesOn, after, hurry, pack.to(new Uint8Array(x.buffer)));
    }), 40000, 'the app').catch(function (e) { delete waiting[key]; throw e; });
  };
  var pack = {
    to: function (d) {
      if (d.toBase64) return d.toBase64();
      for (var t = '', i = 0; i < d.length; i += 32766) t += btoa(String.fromCharCode.apply(null, d.subarray(i, i + 32766)));
      return t;
    },
    from: function (t) {
      if (Uint8Array.fromBase64) return Uint8Array.fromBase64(t);
      var b = atob(t), d = new Uint8Array(b.length);
      for (var i = 0; i < b.length; i++) d[i] = b.charCodeAt(i);
      return d;
    }
  };

  Stream.prototype.change = async function (packets, ahead, goesOn, hurry, age) {
    var s = this, first = packets[0].t, n = 0, after = 0;
    if (!goesOn) s.close();
    s.next = -1;
    packets.forEach(function (p) { n += p.n; });
    ahead.forEach(function (p) { after += p.n; });
    if (n % STEP) throw new Error('odd packets');
    await s.open(packets.concat(ahead));
    if (s.age !== age) throw new Error('left');
    var sound = await s.voices(packets.concat(ahead), goesOn, after, hurry);
    if (s.age !== age) throw new Error('left');
    if (sound.length !== n * 2) throw new Error('length');
    var out = await s.shut(sound, first), same = out.length === packets.length;
    if (s.age !== age) throw new Error('left');
    voicedAt = Date.now();
    return out.map(function (d, i) { return { t: same ? packets[i].t : first + i * 20, d: d }; });
  };

  /**
   * Works on what is held, and gives it to the browser.
   * @param all nothing more is expected soon, so none of it waits
   */
  Stream.prototype.pump = async function (all) {
    var s = this, age = s.age, made;
    while (s.held.length && s.age === age) {
      var h = s.held, goesOn = s.next >= 0 && Math.abs(h[0].t - s.next) < 30, end = 1, take = 0, look, left = s.margin(), calm = left > CALM;
      // where the times jump, something else begins
      while (end < h.length && Math.abs(h[end].t - due(h[end - 1])) <= 30) end++;
      var whole = all || end < h.length, there = due(h[end - 1]) - h[0].t, most = goesOn ? PIECE : FIRST;
      if (!whole && there - AHEAD < (calm ? PIECE : SOON)) break;
      // a scrap at the end goes with the piece before it
      if (whole && there < most + 1200) take = end;
      else while (due(h[take]) - h[0].t <= Math.min(most, there - (whole ? 0 : AHEAD))) take++;
      take = Math.max(1, take);
      for (look = take; look < end && due(h[look]) - h[take].t <= AHEAD; ) look++;
      var packets = h.slice(0, take), last = packets[take - 1];
      try {
        if (s.failed) throw null;
        made = await s.change(packets, h.slice(take, look), goesOn, left < EASE, age);
      } catch (e) {
        if (s.age !== age) return;
        if (e) s.fail(e);
        made = null;
      }
      await s.give(cluster(s.track, made || packets), age);
      if (s.age !== age) return;
      s.next = made ? due(last) : -1;
      s.held.splice(0, take);
    }
  };
  /** What is held goes on by itself when the page brings nothing for a moment. */
  Stream.prototype.settle = function () {
    var s = this;
    clearTimeout(s.idle);
    if (s.held.length) s.idle = setTimeout(function () { if (!s.busy) s.after(function () { return s.pump(true); }).catch(function () {}); }, s.margin() > CALM ? 6 * IDLE : IDLE);
  };

  Stream.prototype.work = async function (data) {
    var s = this, parts;
    try { if (s.raw) throw null; parts = s.read(data); } catch (e) {
      // not what this can open: from here on it goes through untouched, with what was held back
      var all = s.rest.length ? join([s.rest, data]) : data;
      s.rest = new Uint8Array(0);
      s.raw = true;
      if (e) s.fail(e);
      await s.after(function () { return s.pump(true); });
      return s.after(function () { return s.give(all, s.age); });
    }
    for (var i = 0; i < parts.length; i++) {
      if (parts[i].raw) {
        var raws = [parts[i].raw];
        while (parts[i + 1] && parts[i + 1].raw) raws.push(parts[++i].raw);
        await s.after(function () { return s.pump(true); });
        await s.after(function () { return s.give(join(raws), s.age); });
        continue;
      }
      var last = s.held[s.held.length - 1], from = parts[i].packets[0].t;
      // the user went somewhere else: what was held for the old place would only keep the new one waiting
      if (last && Math.abs(from - due(last)) > 30 && s.margin() < 0) s.drop();
      s.held = s.held.concat(parts[i].packets);
    }
    var done = s.after(function () { return s.pump(false); });
    // the page waits as long as nothing can be played. Later it goes on bringing sound meanwhile, which makes longer pieces
    if (s.margin() > 1) done.catch(function () {}); else await done;
  };
  /** Once is a stumble, and the next piece is tried again; from the third on the sound stays as it is. */
  Stream.prototype.fail = function (e) {
    this.close();
    this.fails = (this.fails || 0) + 1;
    B.note('voice: ' + (e && e.message || e));
    if (this.fails > 2 || this.raw) { this.failed = true; B.voiceless(); }
  };

  function own(s) { return s.busy || !s.inside && native.updating.call(s.sb); }
  SB.appendBuffer = function (data) {
    var s = streams.get(this);
    if (!s || s.raw && !s.jobs) return native.append.call(this, data);
    if (own(s)) throw refuse();
    var bytes = ArrayBuffer.isView(data) ? new Uint8Array(data.buffer, data.byteOffset, data.byteLength).slice() : new Uint8Array(data).slice(), turn = ++s.turn;
    s.busy = true;
    clearTimeout(s.idle);
    Promise.resolve().then(function () { s.tell('updatestart'); return s.work(bytes); }).then(function () { return ''; }, function (e) { return e || 'error'; }).then(function (e) {
      if (s.turn !== turn) return;
      s.busy = false;
      if (e && e.message !== 'left') { B.note('voice: append, ' + (e.message || e)); s.tell('error'); } else s.tell('update');
      s.tell('updateend');
      if (!s.busy) s.settle();
    });
  };
  SB.abort = function () {
    var s = streams.get(this), was = s && s.busy, stopped;
    native.abort.call(this);
    if (!s) return;
    s.fresh();
    // the end of a step under way is still to be told, and it isn't the page's
    if (s.landed) { s.skip++; stopped = s.landed; s.landed = null; }
    if (s.held.length && s.margin() < 0) s.drop();
    if (stopped) stopped(true);
    if (was) { s.turn++; s.busy = false; s.tell('abort'); s.tell('updateend'); }
    if (!s.busy) s.settle();
  };
  SB.remove = function (a, b) {
    var s = streams.get(this), sb = this;
    if (!s) return native.remove.call(sb, a, b);
    if (own(s)) throw refuse();
    var some = s.held.filter(function (p) { return p.t < a * 1000 || p.t >= b * 1000; });
    if (some.length < s.held.length) { s.drop(); s.held = some; s.settle(); }
    if (!s.inside) return native.remove.call(sb, a, b);
    // ours is under way
    var turn = ++s.turn;
    s.busy = true;
    s.after(function () { return s.step(function () { native.remove.call(sb, a, b); }, s.age); }).catch(function () {}).then(function () {
      if (s.turn !== turn) return;
      s.busy = false;
      s.tell('update'); s.tell('updateend');
      if (!s.busy) s.settle();
    });
  };
  if (native.type) SB.changeType = function (type) {
    var s = streams.get(this);
    if (s && own(s)) throw refuse();
    native.type.call(this, type);
    if (s) { s.fresh(); s.drop(); s.raw = !/^audio\/webm.*opus/i.test(type); }
  };
  define(SB, 'updating', { get: function () { var s = streams.get(this); return s ? own(s) : native.updating.call(this); } });
  define(SB, 'buffered', { get: function () {
    var r = native.buffered.call(this), s = streams.get(this), all = [], out = [];
    if (!s || !s.held.length) return r;
    for (var i = 0; i < r.length; i++) all.push([r.start(i), r.end(i)]);
    s.held.forEach(function (p) { all.push([p.t / 1000, due(p) / 1000]); });
    all.sort(function (a, b) { return a[0] - b[0]; }).forEach(function (x) {
      var last = out[out.length - 1];
      if (last && x[0] <= last[1] + 0.03) last[1] = Math.max(last[1], x[1]); else out.push(x);
    });
    function edge(k) { return function (i) { if (!(i < out.length)) throw new DOMException('no such range', 'IndexSizeError'); return out[i][k]; }; }
    return Object.create(TimeRanges.prototype, { length: { value: out.length }, start: { value: edge(0) }, end: { value: edge(1) } });
  } });
  MS.addSourceBuffer = function (type) {
    var sb = native.add.call(this, type);
    if (C.voice && /^audio\//i.test(type)) {
      streams.set(sb, new Stream(sb, type, this));
      B.note('voice: ' + type);
    }
    return sb;
  };
  MS.removeSourceBuffer = function (sb) {
    var s = streams.get(sb);
    native.drop.call(this, sb);
    if (s) { clearTimeout(s.idle); s.turn++; s.busy = false; s.drop(); streams.delete(sb); }
  };
  MS.endOfStream = function (error) {
    var ms = this, args = arguments, late = [];
    for (var i = 0; i < ms.sourceBuffers.length; i++) {
      var s = streams.get(ms.sourceBuffers[i]);
      if (ms.sourceBuffers[i].updating) throw refuse();
      if (s && (s.held.length || s.jobs)) late.push(s);
    }
    if (error || !late.length) return native.end.apply(ms, args);
    // the last of it is still held
    var turns = late.map(function (s) { return s.turn; });
    Promise.all(late.map(function (s) { clearTimeout(s.idle); return s.after(function () { return s.pump(true); }); })).then(function () {
      if (ms.readyState === 'open' && late.every(function (s, i) { return s.turn === turns[i]; })) native.end.apply(ms, args);
    }).catch(function () {});
  };
  var urls = new WeakMap(), makeUrl = URL.createObjectURL;
  URL.createObjectURL = function (o) {
    var u = makeUrl.apply(this, arguments);
    if (o instanceof MediaSource) urls.set(o, u);
    return u;
  };
  // a player in a thread of its own is out of reach
  define(MediaSource, 'canConstructInDedicatedWorker', { get: function () { return !C.voice; } });

  /* ---------- a video whose sound didn't come this way is told about, once ---------- */
  var began = 0, told = false;
  document.addEventListener('loadstart', function () { began = Date.now(); told = false; }, true);
  document.addEventListener('timeupdate', function (e) {
    var v = e.target;
    if (!C.voice || told || v.muted || v.paused || v.currentTime < 4 || Date.now() - began < 6000) return;
    told = true;
    if (voicedAt < began) { B.note('voice: the sound did not come through here, ' + (v.currentSrc || '').slice(0, 30)); B.voiceless(); }
  }, true);

  return function (key, ok) { if (waiting[key]) waiting[key](ok); };
}
