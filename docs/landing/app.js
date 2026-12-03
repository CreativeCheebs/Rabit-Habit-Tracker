/* Rabit landing page: live demos, scroll reveal, lightbox. No dependencies. */
(function () {
  'use strict';
  var reduceMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches;

  /* ---------- Hero demo: mini Today screen ---------- */
  var HABITS = [
    { name: 'Read 10 pages', pts: 3, state: null },
    { name: 'Walk outside', pts: 2, state: null },
    { name: 'Drink water', pts: 1, state: null }
  ];
  var ORDER = [null, 'done', 'partial', 'skipped'];
  var LABEL = { done: 'done', partial: 'partly done', skipped: 'skipped' };
  var CIRC = 2 * Math.PI * 34;
  var list = document.getElementById('demoHabits');
  var ringFill = document.getElementById('ringFill');
  var ringCount = document.getElementById('ringCount');
  var status = document.getElementById('demoStatus');
  var points = document.getElementById('demoPoints');
  var undoBtn = document.getElementById('demoUndo');
  var lastUndo = null;

  ringFill.style.strokeDasharray = String(CIRC);
  ringFill.style.strokeDashoffset = String(CIRC);

  function dotIcon(state) {
    if (state === 'done') {
      return '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="3" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M20 6 9 17l-5-5"/></svg>';
    }
    if (state === 'skipped') {
      return '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="3" stroke-linecap="round" aria-hidden="true"><path d="M18 6 6 18M6 6l12 12"/></svg>';
    }
    if (state === 'partial') {
      return '<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M12 3a9 9 0 1 0 0 18z"/></svg>';
    }
    return '';
  }

  function render() {
    var done = 0, pts = 0;
    HABITS.forEach(function (h, i) {
      var li = list.children[i];
      var btn = li.querySelector('button');
      btn.setAttribute('data-state', h.state || 'todo');
      btn.setAttribute('aria-label', h.name + (h.state ? ', ' + LABEL[h.state] : ', not logged yet'));
      btn.innerHTML = dotIcon(h.state);
      if (h.state === 'done') { done += 1; pts += h.pts; }
      else if (h.state === 'partial') { pts += 1; }
    });
    ringCount.textContent = done + ' of ' + HABITS.length;
    ringFill.style.strokeDashoffset = String(CIRC * (1 - done / HABITS.length));
    points.textContent = '+' + pts + ' pts today';
    undoBtn.hidden = !lastUndo;
  }

  HABITS.forEach(function (h, i) {
    var li = document.createElement('li');
    var btn = document.createElement('button');
    btn.type = 'button';
    btn.className = 'demo-dot';
    btn.addEventListener('click', function () {
      lastUndo = HABITS.map(function (x) { return x.state; });
      h.state = ORDER[(ORDER.indexOf(h.state) + 1) % ORDER.length];
      status.textContent = h.state
        ? h.name + ': ' + LABEL[h.state] + '.'
        : h.name + ': cleared.';
      render();
    });
    var nm = document.createElement('span');
    nm.className = 'nm';
    nm.textContent = h.name;
    var pts = document.createElement('span');
    pts.className = 'pts';
    pts.textContent = '+' + h.pts;
    li.append(btn, nm, pts);
    list.append(li);
  });

  undoBtn.addEventListener('click', function () {
    if (!lastUndo) return;
    HABITS.forEach(function (h, i) { h.state = lastUndo[i]; });
    lastUndo = null;
    status.textContent = 'Undone. Tap a circle to check in.';
    render();
  });
  render();

  /* ---------- Week demo: days with progress ---------- */
  var DAYS = ['M', 'T', 'W', 'T', 'F', 'S', 'S'];
  var week = [true, true, false, true, false, true, false];
  var weekDays = document.getElementById('weekDays');
  var weekCount = document.getElementById('weekCount');
  var weekSub = document.getElementById('weekSub');

  function renderWeek() {
    var n = week.filter(Boolean).length;
    weekCount.textContent = n + ' of 7';
    weekSub.textContent = n > 0 ? 'Streak held · nothing here is red.' : 'A rest day — nothing here is red either.';
    Array.prototype.forEach.call(weekDays.children, function (b, i) {
      b.setAttribute('aria-pressed', week[i] ? 'true' : 'false');
    });
  }
  DAYS.forEach(function (d, i) {
    var b = document.createElement('button');
    b.type = 'button';
    b.className = 'day';
    b.setAttribute('aria-pressed', week[i] ? 'true' : 'false');
    b.setAttribute('aria-label', 'Toggle day ' + (i + 1));
    b.innerHTML = '<span>' + d + '</span>';
    b.addEventListener('click', function () {
      week[i] = !week[i];
      renderWeek();
    });
    weekDays.append(b);
  });
  renderWeek();

  /* ---------- Scroll reveal + builder sequence ---------- */
  var io = new IntersectionObserver(function (entries) {
    entries.forEach(function (e) {
      if (e.isIntersecting) {
        e.target.classList.add('in');
        io.unobserve(e.target);
      }
    });
  }, { threshold: 0.2 });
  document.querySelectorAll('.reveal').forEach(function (el) { io.observe(el); });
  var builder = document.getElementById('builderAnim');
  if (builder) {
    if (reduceMotion) {
      builder.classList.add('in');
    } else {
      new IntersectionObserver(function (entries, obs) {
        entries.forEach(function (e) {
          if (e.isIntersecting) {
            // Replay from the top each time it scrolls into view.
            builder.classList.remove('in');
            void builder.offsetWidth;
            builder.classList.add('in');
            obs.disconnect();
          }
        });
      }, { threshold: 0.4 }).observe(builder);
    }
  }

  /* ---------- Lightbox for framed screenshots ---------- */
  var box = document.getElementById('lightbox');
  var boxImg = document.getElementById('lightboxImg');
  document.querySelectorAll('.phone img, .browser img').forEach(function (img) {
    img.setAttribute('tabindex', '0');
    img.setAttribute('role', 'button');
    img.setAttribute('aria-label', 'Enlarge: ' + img.alt);
    function open() {
      boxImg.src = img.currentSrc || img.src;
      boxImg.alt = img.alt;
      box.hidden = false;
      document.body.style.overflow = 'hidden';
      boxImg.focus();
    }
    img.addEventListener('click', open);
    img.addEventListener('keydown', function (ev) {
      if (ev.key === 'Enter' || ev.key === ' ') { ev.preventDefault(); open(); }
    });
  });
  function close() {
    box.hidden = true;
    boxImg.removeAttribute('src');
    document.body.style.overflow = '';
  }
  box.addEventListener('click', close);
  document.addEventListener('keydown', function (ev) {
    if (ev.key === 'Escape' && !box.hidden) close();
  });
})();
