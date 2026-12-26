// The website's own script: the HUD editor, themes, screenshot viewer, feature search and copy buttons.
// It loads nothing and saves nothing.
(() => {
  'use strict';
  const $ = (s, root = document) => root.querySelector(s);
  const $$ = (s, root = document) => [...root.querySelectorAll(s)];
  const root = document.documentElement;
  const status = $('#status');
  const say = text => { status.textContent = ''; requestAnimationFrame(() => { status.textContent = text; }); };

  // ---- HUD editor ----
  const scene = $('#scene');
  const boxes = $$('.box', scene);
  const undoButton = $('#undo');
  const guideX = $('.guide.x', scene), guideY = $('.guide.y', scene);
  const history = [];
  const EDGE = 8, SNAP = 6;
  const clamp = (n, lo, hi) => Math.min(hi, Math.max(lo, n));

  const read = box => ({ box, x: box.style.getPropertyValue('--x'), y: box.style.getPropertyValue('--y'), hidden: box.hidden });
  const write = s => {
    for (const k of ['x', 'y']) s[k] ? s.box.style.setProperty('--' + k, s[k]) : s.box.style.removeProperty('--' + k);
    s.box.hidden = s.hidden;
  };
  const remember = states => { history.push(states); undoButton.disabled = false; };
  const place = box => ({ x: box.offsetLeft, y: box.offsetTop, w: box.offsetWidth, h: box.offsetHeight });
  // Where the box really is: its position is a share of the free space, so it stays inside at any size.
  const where = box => {
    const a = box.getBoundingClientRect(), b = scene.getBoundingClientRect();
    return { x: a.left - b.left - scene.clientLeft, y: a.top - b.top - scene.clientTop, w: a.width, h: a.height };
  };
  const moveTo = (box, x, y) => {
    const { w, h } = place(box);
    const freeX = scene.clientWidth - w, freeY = scene.clientHeight - h;
    box.style.setProperty('--x', freeX > 0 ? clamp(x / freeX * 100, 0, 100) : 0);
    box.style.setProperty('--y', freeY > 0 ? clamp(y / freeY * 100, 0, 100) : 0);
  };

  // Lines a box up with the scene's edges and middle and with the other boxes.
  const snap = (start, size, end, others) => {
    let best = null;
    const tryLine = (line, offset) => {
      const gap = Math.abs(start + offset - line);
      if (gap <= SNAP && (!best || gap < best.gap)) best = { gap, line, at: line - offset };
    };
    tryLine(EDGE, 0); tryLine(end - EDGE, size); tryLine(end / 2, size / 2);
    for (const [a, b] of others) { tryLine(a, 0); tryLine(b, size); tryLine(b + EDGE, 0); tryLine(a - EDGE, size); }
    return best;
  };

  for (const box of boxes) {
    let drag = null;
    box.addEventListener('pointerdown', e => {
      if (e.button || e.target.closest('button')) return;
      const at = where(box);
      drag = { before: read(box), dx: e.clientX - at.x, dy: e.clientY - at.y, moved: false,
        others: boxes.filter(b => b !== box && b.offsetParent).map(where) };
      box.setPointerCapture(e.pointerId);
    });
    box.addEventListener('pointermove', e => {
      if (!drag) return;
      const { w, h } = place(box);
      let x = e.clientX - drag.dx, y = e.clientY - drag.dy;
      const sx = snap(x, w, scene.clientWidth, drag.others.map(o => [o.x, o.x + o.w]));
      const sy = snap(y, h, scene.clientHeight, drag.others.map(o => [o.y, o.y + o.h]));
      if (sx) x = sx.at;
      if (sy) y = sy.at;
      guideX.hidden = !sx; guideY.hidden = !sy;
      if (sx) guideX.style.left = sx.line + 'px';
      if (sy) guideY.style.top = sy.line + 'px';
      if (!drag.moved) { drag.moved = true; box.classList.add('dragging'); }
      moveTo(box, x, y);
    });
    const drop = () => {
      if (!drag) return;
      if (drag.moved) remember([drag.before]);
      drag = null;
      box.classList.remove('dragging');
      guideX.hidden = guideY.hidden = true;
    };
    box.addEventListener('pointerup', drop);
    box.addEventListener('pointercancel', drop);

    const hide = () => {
      remember([read(box)]);
      box.hidden = true;
      undoButton.focus({ preventScroll: true });
      say(box.dataset.name + ' hidden. Undo brings it back.');
    };
    $('button', box).addEventListener('click', hide);
    box.addEventListener('keydown', e => {
      if (e.target !== box) return;
      if (e.key === 'Delete' || e.key === 'Backspace') { e.preventDefault(); hide(); return; }
      const step = { ArrowLeft: [-1, 0], ArrowRight: [1, 0], ArrowUp: [0, -1], ArrowDown: [0, 1] }[e.key];
      if (!step) return;
      e.preventDefault();
      if (!e.repeat) remember([read(box)]);
      const at = where(box), by = e.shiftKey ? 1 : 10;
      moveTo(box, at.x + step[0] * by, at.y + step[1] * by);
    });
  }

  const undo = () => {
    const last = history.pop();
    if (last) last.forEach(write);
    undoButton.disabled = !history.length;
  };
  undoButton.addEventListener('click', undo);
  $('.editor').addEventListener('keydown', e => {
    if ((e.ctrlKey || e.metaKey) && !e.shiftKey && e.key.toLowerCase() === 'z') { e.preventDefault(); undo(); }
  });
  $('#reset').addEventListener('click', () => {
    if (boxes.every(b => !b.hidden && !b.style.getPropertyValue('--x'))) return;
    remember(boxes.map(read));
    boxes.forEach(box => write({ box, x: '', y: '', hidden: false }));
  });

  // The cooldown box counts down like in game, only while you can see it.
  const cooldown = $('#cooldown'), cooldownBar = $('#cooldown-bar');
  let left = 80, seen = true;
  new IntersectionObserver(([e]) => { seen = e.isIntersecting; }).observe(scene);
  setInterval(() => {
    if (!seen || document.hidden) return;
    left = left > 0 ? left - 1 : 120;
    cooldown.textContent = !left ? 'Ready' : left >= 60 ? `${Math.floor(left / 60)}m ${left % 60}s` : `${left}s`;
    cooldownBar.style.setProperty('--v', 100 - left / 1.2 + '%');
  }, 1000);

  // ---- Themes: the mod's own colors, on the whole page ----
  for (const input of $$('.themes input')) {
    input.addEventListener('change', () => {
      const [accent, back] = input.value.split(' ');
      $('#theme-name').textContent = input.dataset.name;
      if (input.dataset.name === 'Original') { root.removeAttribute('data-look'); return; }
      root.dataset.look = '';
      root.style.setProperty('--theme', accent);
      root.style.setProperty('--theme-back', back);
    });
  }

  // ---- Screenshot viewer ----
  const tabs = $$('[role=tab]');
  const panels = tabs.map(t => $('#' + t.getAttribute('aria-controls')));
  const show = (i, focus) => {
    tabs.forEach((t, n) => {
      t.setAttribute('aria-selected', n === i);
      t.tabIndex = n === i ? 0 : -1;
      panels[n].hidden = n !== i;
    });
    const strip = tabs[i].parentElement;
    if (strip.scrollWidth > strip.clientWidth) strip.scrollTo({ left: tabs[i].offsetLeft - 20, behavior: 'smooth' });
    if (focus) tabs[i].focus({ preventScroll: true });
  };
  tabs.forEach((tab, i) => {
    tab.addEventListener('click', () => show(i));
    tab.addEventListener('keydown', e => {
      const n = tabs.length;
      const to = { ArrowDown: i + 1, ArrowRight: i + 1, ArrowUp: i - 1, ArrowLeft: i - 1, Home: 0, End: n - 1 }[e.key];
      if (to === undefined) return;
      e.preventDefault();
      show((to + n) % n, true);
    });
  });

  const viewer = $('#viewer'), big = $('img', viewer);
  let current = 0;
  const open = i => {
    current = (i + tabs.length) % tabs.length;
    const link = $('a', panels[current]);
    big.src = link.href;
    big.alt = $('img', link).alt;
    $('p', viewer).textContent = tabs[current].textContent;
    show(current);
    if (!viewer.open) viewer.showModal();
  };
  panels.forEach((p, i) => $('a', p).addEventListener('click', e => {
    if (e.ctrlKey || e.metaKey || e.shiftKey) return;
    e.preventDefault();
    open(i);
  }));
  $('#prev').addEventListener('click', () => open(current - 1));
  $('#next').addEventListener('click', () => open(current + 1));
  viewer.addEventListener('click', e => { if (e.target === viewer) viewer.close(); });
  viewer.addEventListener('keydown', e => {
    if (e.key === 'ArrowLeft') open(current - 1);
    if (e.key === 'ArrowRight') open(current + 1);
  });

  // ---- Feature search ----
  const search = $('#search'), found = $('#found');
  const topics = $$('#features details').map(el => ({
    el, name: $('.name', el).textContent.toLowerCase(),
    items: $$('li', el).map(li => ({ li, text: li.textContent.toLowerCase() })),
  }));
  search.addEventListener('input', () => {
    const words = search.value.toLowerCase().split(/\s+/).filter(Boolean);
    let count = 0;
    for (const { el, name, items } of topics) {
      let hits = 0;
      for (const { li, text } of items) {
        const hit = words.every(w => text.includes(w) || name.includes(w));
        li.hidden = !hit;
        hits += hit;
      }
      count += hits;
      el.hidden = !hits;
      el.open = words.length > 0 && hits > 0;
    }
    found.textContent = !words.length ? '' : !count ? 'Nothing found. Try one word, like "chest".' : count === 1 ? '1 feature' : count + ' features';
  });

  // ---- Copy ----
  const copy = async (button, text) => {
    try {
      await navigator.clipboard.writeText(text);
      say('Copied ' + text.trim());
      button.classList.add('copied');
      setTimeout(() => button.classList.remove('copied'), 1400);
    } catch { say('Your browser blocked copying.'); }
  };
  for (const button of $$('[data-copy]')) button.addEventListener('click', () => copy(button, button.dataset.copy));

  // ---- Mods folder ----
  const folder = $('#folder');
  const pick = input => {
    folder.dataset.copy = input.value;
    $('code', folder).textContent = input.value;
  };
  const systems = $$('input[name=system]');
  systems.forEach(i => i.addEventListener('change', () => pick(i)));
  const agent = navigator.userAgent;
  const mine = /Mac/.test(agent) && !/iPhone|iPad/.test(agent) ? 1 : /Linux/.test(agent) && !/Android/.test(agent) ? 2 : 0;
  systems[mine].checked = true;
  pick(systems[mine]);
})();
