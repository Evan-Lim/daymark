/**
 * Safe DOM builders (zero innerHTML interpolation of user text) & crisp inline SVG icons.
 */

export function h(tag, props = null, ...children) {
  const el = document.createElement(tag);
  if (props) {
    for (const [k, v] of Object.entries(props)) {
      if (v === null || v === undefined || v === false) continue;
      if (k === 'className') el.className = v;
      else if (k === 'style' && typeof v === 'object') Object.assign(el.style, v);
      else if (k === 'dataset' && typeof v === 'object') {
        for (const [dk, dv] of Object.entries(v)) el.dataset[dk] = String(dv);
      } else if (k.startsWith('on') && typeof v === 'function') {
        el.addEventListener(k.slice(2).toLowerCase(), v);
      } else if (k === 'value') {
        el.value = v;
      } else if (k === 'checked') {
        el.checked = Boolean(v);
      } else if (k === 'disabled') {
        el.disabled = Boolean(v);
      } else {
        el.setAttribute(k, v === true ? '' : String(v));
      }
    }
  }
  const append = (item) => {
    if (item === null || item === undefined || item === false) return;
    if (Array.isArray(item)) {
      for (const c of item) append(c);
    } else if (item instanceof Node) {
      el.appendChild(item);
    } else {
      el.appendChild(document.createTextNode(String(item)));
    }
  };
  for (const child of children) append(child);
  return el;
}

const SVG_NS = 'http://www.w3.org/2000/svg';

function svgIcon(paths, size = 18) {
  const svg = document.createElementNS(SVG_NS, 'svg');
  svg.setAttribute('width', String(size));
  svg.setAttribute('height', String(size));
  svg.setAttribute('viewBox', '0 0 24 24');
  svg.setAttribute('fill', 'none');
  svg.setAttribute('stroke', 'currentColor');
  svg.setAttribute('stroke-width', '2');
  svg.setAttribute('stroke-linecap', 'round');
  svg.setAttribute('stroke-linejoin', 'round');
  svg.setAttribute('aria-hidden', 'true');
  for (const d of paths) {
    const p = document.createElementNS(SVG_NS, 'path');
    p.setAttribute('d', d);
    svg.appendChild(p);
  }
  return svg;
}

export const icons = {
  focus: (s = 19) => svgIcon(['M22 11.08V12a10 10 0 1 1-5.93-9.14', 'M22 4 12 14.01l-3-3'], s),
  stats: (s = 19) => svgIcon(['M18 20V10', 'M12 20V4', 'M6 20v-6'], s),
  timeline: (s = 19) => svgIcon(['M3 6h18', 'M3 12h12', 'M3 18h16'], s),
  teams: (s = 19) => svgIcon(['M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2', 'M9 7a4 4 0 1 0 0 .01', 'M22 21v-2a4 4 0 0 0-3-3.87', 'M16 3.13a4 4 0 0 1 0 7.75'], s),
  play: (s = 18) => svgIcon(['M6 4l14 8-14 8V4z'], s),
  stop: (s = 18) => svgIcon(['M6 6h12v12H6z'], s),
  plus: (s = 18) => svgIcon(['M12 5v14', 'M5 12h14'], s),
  check: (s = 14) => svgIcon(['M20 6 9 17l-5-5'], s),
  trash: (s = 16) => svgIcon(['M3 6h18', 'M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6', 'M8 6V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2'], s),
  edit: (s = 16) => svgIcon(['M11 4H4a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2v-7', 'M18.5 2.5a2.12 2.12 0 0 1 3 3L12 15l-4 1 1-4 9.5-9.5z'], s),
  history: (s = 18) => svgIcon(['M3 12a9 9 0 1 0 3-6.7L3 8', 'M3 3v5h5', 'M12 7v5l3 2'], s),
  calendar: (s = 16) => svgIcon(['M19 4H5a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V6a2 2 0 0 0-2-2z', 'M16 2v4', 'M8 2v4', 'M3 10h18'], s),
  chevronLeft: (s = 18) => svgIcon(['M15 18l-6-6 6-6'], s),
  chevronRight: (s = 18) => svgIcon(['M9 18l6-6-6-6'], s),
  back: (s = 18) => svgIcon(['M19 12H5', 'M12 19l-7-7 7-7'], s),
  link: (s = 17) => svgIcon(['M10 13a5 5 0 0 0 7.54.54l3-3a5 5 0 0 0-7.07-7.07l-1.72 1.71', 'M14 11a5 5 0 0 0-7.54-.54l-3 3a5 5 0 0 0 7.07 7.07l1.71-1.71'], s),
  close: (s = 18) => svgIcon(['M18 6 6 18', 'M6 6l12 12'], s),
  shield: (s = 15) => svgIcon(['M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z'], s),
  logout: (s = 17) => svgIcon(['M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4', 'M16 17l5-5-5-5', 'M21 12H9'], s),
  users: (s = 16) => svgIcon(['M17 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2', 'M9 7a4 4 0 1 0 0 .01', 'M23 21v-2a4 4 0 0 0-3-3.87', 'M16 3.13a4 4 0 0 1 0 7.75'], s),
};

export function createAvatar(photoUrl, displayName, isStudying = false) {
  const cls = isStudying ? 'avatar studying-ring' : 'avatar';
  const initial = (String(displayName || 'T').trim()[0] || 'T').toUpperCase();
  if (photoUrl) {
    const img = h('img', {
      src: photoUrl,
      alt: `${displayName || 'User'} avatar`,
      referrerpolicy: 'no-referrer',
    });
    const wrap = h('div', { className: cls }, img);
    img.addEventListener('error', () => {
      wrap.replaceChildren(document.createTextNode(initial));
    });
    return wrap;
  }
  return h('div', { className: cls }, initial);
}

export function showToast(message, options = {}) {
  const root = document.getElementById('toast-root');
  if (!root) return;
  const el = h(
    'div',
    { className: 'toast' },
    h('span', null, message),
    options.actionLabel
      ? h(
          'button',
          {
            className: 'toast-undo',
            onClick: () => {
              el.remove();
              if (options.onAction) options.onAction();
            },
          },
          options.actionLabel,
        )
      : null,
  );
  root.appendChild(el);
  const timeout = options.durationMs || 4200;
  setTimeout(() => {
    el.remove();
  }, timeout);
}

export function copyText(text) {
  if (navigator.clipboard && navigator.clipboard.writeText) {
    return navigator.clipboard.writeText(text).catch(() => fallbackCopy(text));
  }
  return Promise.resolve(fallbackCopy(text));
}

function fallbackCopy(text) {
  const ta = document.createElement('textarea');
  ta.value = text;
  ta.style.position = 'fixed';
  ta.style.opacity = '0';
  document.body.appendChild(ta);
  ta.select();
  try {
    document.execCommand('copy');
  } catch (_e) {}
  ta.remove();
}
