(function () {
  'use strict';

  var root = document.documentElement;
  var body = document.body;
  var themeKey = 'artifact-json-theme';
  var darkMedia = window.matchMedia('(prefers-color-scheme: dark)');
  var copyIcon = '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" class="h-4 w-4" aria-hidden="true"><rect x="9" y="9" width="11" height="11" rx="2"/><path d="M5 15H4a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1h10a1 1 0 0 1 1 1v1"/></svg>';
  var checkIcon = '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" class="h-4 w-4" aria-hidden="true"><path d="m5 12 4 4L19 6"/></svg>';

  function updateThemeButton() {
    var isDark = root.classList.contains('dark');
    document.querySelectorAll('[data-theme-toggle]').forEach(function (button) {
      button.setAttribute('aria-label', isDark ? 'Switch to light mode' : 'Switch to dark mode');
    });
  }

  function setTheme(theme, persist) {
    root.classList.toggle('dark', theme === 'dark');
    updateThemeButton();
    if (persist) {
      try {
        localStorage.setItem(themeKey, theme);
      } catch (error) {
        // Storage can be unavailable in private modes.
      }
    }
  }

  document.querySelectorAll('[data-theme-toggle]').forEach(function (button) {
    button.addEventListener('click', function () {
      setTheme(root.classList.contains('dark') ? 'light' : 'dark', true);
    });
  });
  updateThemeButton();

  darkMedia.addEventListener('change', function (event) {
    try {
      if (!localStorage.getItem(themeKey)) {
        setTheme(event.matches ? 'dark' : 'light', false);
      }
    } catch (error) {
      setTheme(event.matches ? 'dark' : 'light', false);
    }
  });

  function copyText(text) {
    if (navigator.clipboard && window.isSecureContext) {
      return navigator.clipboard.writeText(text).then(function () {
        return true;
      }).catch(function () {
        return legacyCopy(text);
      });
    }
    return Promise.resolve(legacyCopy(text));
  }

  function legacyCopy(text) {
    var area = document.createElement('textarea');
    area.value = text;
    area.setAttribute('readonly', '');
    area.style.position = 'fixed';
    area.style.opacity = '0';
    document.body.appendChild(area);
    area.select();
    var ok = false;
    try {
      ok = document.execCommand('copy');
    } catch (error) {
      ok = false;
    }
    document.body.removeChild(area);
    return ok;
  }

  document.querySelectorAll('[data-copy-text]').forEach(function (button) {
    button.addEventListener('click', function () {
      var text = button.getAttribute('data-copy-text') || '';
      copyText(text).then(function (ok) {
        if (!ok) {
          return;
        }
        var original = button.innerHTML;
        button.innerHTML = checkIcon;
        button.classList.add('is-copied');
        window.setTimeout(function () {
          button.innerHTML = original;
          button.classList.remove('is-copied');
        }, 1600);
      });
    });
  });

  document.querySelectorAll('.docs-prose .highlight').forEach(function (container) {
    var pre = container.querySelector('pre');
    if (!pre) {
      return;
    }
    container.classList.add('group');
    var button = document.createElement('button');
    button.type = 'button';
    button.className = 'code-copy';
    button.setAttribute('aria-label', 'Copy code');
    button.innerHTML = copyIcon;
    button.addEventListener('click', function () {
      copyText(pre.innerText).then(function (ok) {
        if (!ok) {
          return;
        }
        button.innerHTML = checkIcon;
        button.classList.add('is-copied');
        button.setAttribute('aria-label', 'Code copied');
        window.setTimeout(function () {
          button.innerHTML = copyIcon;
          button.classList.remove('is-copied');
          button.setAttribute('aria-label', 'Copy code');
        }, 1600);
      });
    });
    container.appendChild(button);
  });

  document.querySelectorAll('.docs-prose table').forEach(function (table) {
    if (table.parentElement && table.parentElement.classList.contains('table-wrap')) {
      return;
    }
    var wrapper = document.createElement('div');
    wrapper.className = 'table-wrap';
    table.parentNode.insertBefore(wrapper, table);
    wrapper.appendChild(table);
  });

  var tocLinks = Array.prototype.slice.call(document.querySelectorAll('[data-toc-link]'));
  if (tocLinks.length > 0) {
    var headings = tocLinks.map(function (link) {
      var id = link.getAttribute('href');
      return id && id.charAt(0) === '#' ? document.getElementById(id.slice(1)) : null;
    }).filter(Boolean);

    var ticking = false;
    var updateToc = function () {
      ticking = false;
      var active = headings.length > 0 ? headings[0] : null;
      headings.forEach(function (heading) {
        if (heading.getBoundingClientRect().top <= 128) {
          active = heading;
        }
      });
      if (!active) {
        return;
      }
      tocLinks.forEach(function (link) {
        link.classList.toggle('toc-link-active', link.getAttribute('href') === '#' + active.id);
      });
    };

    updateToc();
    window.addEventListener('scroll', function () {
      if (!ticking) {
        ticking = true;
        window.requestAnimationFrame(updateToc);
      }
    }, { passive: true });
  }

  var mobileNav = document.getElementById('mobile-nav');
  var navOpenButton = document.querySelector('[data-nav-open]');

  function setNav(open) {
    if (!mobileNav) {
      return;
    }
    mobileNav.classList.toggle('hidden', !open);
    mobileNav.setAttribute('aria-hidden', String(!open));
    body.classList.toggle('overflow-hidden', open);
    if (navOpenButton) {
      navOpenButton.setAttribute('aria-expanded', String(open));
    }
    if (open) {
      var closeButton = mobileNav.querySelector('[data-nav-close]');
      if (closeButton) {
        closeButton.focus();
      }
    }
  }

  if (navOpenButton) {
    navOpenButton.addEventListener('click', function () {
      closeSearch();
      setNav(true);
    });
  }
  if (mobileNav) {
    mobileNav.querySelectorAll('[data-nav-close]').forEach(function (button) {
      button.addEventListener('click', function () {
        setNav(false);
      });
    });
    mobileNav.querySelectorAll('a').forEach(function (link) {
      link.addEventListener('click', function () {
        setNav(false);
      });
    });
  }

  var dialog = document.getElementById('search-dialog');
  var input = document.getElementById('search-input');
  var results = document.getElementById('search-results');
  var indexUrl = body.getAttribute('data-search-index');
  var baseUrl = body.getAttribute('data-base-url') || '.';
  var documents = null;
  var loading = null;
  var matches = [];
  var activeIndex = -1;
  var debounceTimer = null;
  var searchEmptyState = results ? results.innerHTML : '';

  function urlFor(location) {
    var loc = String(location || '').replace(/^\.?\//, '');
    var base = baseUrl || '.';
    if (base === './') {
      base = '.';
    }
    return base + '/' + loc;
  }

  function locationLabel(location) {
    var clean = String(location || '').replace(/#.*$/, '').replace(/\/$/, '');
    return clean || 'Home';
  }

  function escapeHtml(value) {
    return String(value).replace(/[&<>"']/g, function (character) {
      return {
        '&': '&amp;',
        '<': '&lt;',
        '>': '&gt;',
        '"': '&quot;',
        "'": '&#39;'
      }[character];
    });
  }

  function escapeRegExp(value) {
    return String(value).replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
  }

  function snippet(text, terms) {
    if (!text) {
      return 'Open this page for details.';
    }
    var lower = text.toLowerCase();
    var position = -1;
    terms.forEach(function (term) {
      var found = lower.indexOf(term);
      if (found !== -1 && (position === -1 || found < position)) {
        position = found;
      }
    });
    var start = position > 60 ? position - 60 : 0;
    var value = text.slice(start, start + 210);
    if (start > 0) {
      value = '... ' + value;
    }
    if (start + 210 < text.length) {
      value += ' ...';
    }
    value = escapeHtml(value);
    terms.forEach(function (term) {
      if (!term) {
        return;
      }
      value = value.replace(new RegExp('(' + escapeRegExp(term) + ')', 'ig'), '<mark>$1</mark>');
    });
    return value;
  }

  function loadIndex() {
    if (loading) {
      return loading;
    }
    loading = fetch(indexUrl)
      .then(function (response) {
        if (!response.ok) {
          throw new Error('Search index request failed with ' + response.status);
        }
        return response.json();
      })
      .then(function (data) {
        documents = (data.docs || []).map(function (doc) {
          return {
            title: doc.title || '',
            text: doc.text || '',
            location: doc.location || '',
            _title: (doc.title || '').toLowerCase(),
            _text: (doc.text || '').toLowerCase()
          };
        });
        return documents;
      })
      .catch(function () {
        documents = [];
        return documents;
      });
    return loading;
  }

  function score(doc, terms) {
    var scoreValue = 0;
    terms.forEach(function (term) {
      if (doc._title === term) {
        scoreValue += 140;
      } else if (doc._title.indexOf(term) === 0) {
        scoreValue += 90;
      } else if (doc._title.indexOf(term) !== -1) {
        scoreValue += 60;
      }
      if (doc._text.indexOf(term) !== -1) {
        scoreValue += 12;
        var occurrences = doc._text.split(term).length - 1;
        scoreValue += Math.min(occurrences, 8) * 2;
      }
    });
    if (String(doc.location).slice(-1) === '/') {
      scoreValue += 2;
    }
    return scoreValue;
  }

  function renderEmpty(message) {
    results.innerHTML = '<div class="px-4 py-10 text-center text-sm text-slate-500 dark:text-slate-400">' +
      '<div class="mx-auto mb-3 flex h-10 w-10 items-center justify-center rounded-full bg-slate-100 text-slate-400 dark:bg-white/5 dark:text-slate-500">' +
      '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" class="h-5 w-5" aria-hidden="true"><circle cx="11" cy="11" r="7"/><path d="m20 20-3.5-3.5"/></svg>' +
      '</div><p>' + message + '</p></div>';
  }

  function renderResults() {
    if (!results) {
      return;
    }
    if (!matches.length) {
      renderEmpty('No results found. Try a different term, class, or RFC.');
      return;
    }
    var terms = input.value.toLowerCase().split(/\s+/).filter(Boolean);
    results.innerHTML = matches.map(function (match, index) {
      var active = index === activeIndex ? ' search-result-active' : '';
      return '<a href="' + escapeHtml(urlFor(match.location)) + '" class="search-result' + active + '" role="option" aria-selected="' + (index === activeIndex) + '" data-search-result data-index="' + index + '">' +
        '<span class="flex items-center justify-between gap-3">' +
        '<span class="truncate text-[13px] font-semibold text-slate-900 dark:text-white">' + escapeHtml(match.title || 'Untitled') + '</span>' +
        '<span class="shrink-0 rounded bg-slate-100 px-1.5 py-0.5 font-mono text-[10px] text-slate-400 dark:bg-white/5 dark:text-slate-500">' + escapeHtml(locationLabel(match.location)) + '</span>' +
        '</span>' +
        '<span class="line-clamp-2 text-xs leading-5 text-slate-500 dark:text-slate-400">' + snippet(match.text, terms) + '</span>' +
        '</a>';
    }).join('');
  }

  function runSearch() {
    var query = input.value.trim().toLowerCase();
    if (!query) {
      matches = [];
      activeIndex = -1;
      results.innerHTML = searchEmptyState;
      return;
    }
    loadIndex().then(function (docs) {
      var terms = query.split(/\s+/).filter(Boolean);
      matches = docs.map(function (doc) {
        return { doc: doc, score: score(doc, terms) };
      }).filter(function (entry) {
        return entry.score > 0;
      }).sort(function (left, right) {
        return right.score - left.score || left.doc.title.localeCompare(right.doc.title);
      }).slice(0, 10).map(function (entry) {
        return entry.doc;
      });
      activeIndex = matches.length ? 0 : -1;
      renderResults();
    });
  }

  function openSearch() {
    if (!dialog || !input) {
      return;
    }
    setNav(false);
    dialog.classList.remove('hidden');
    dialog.classList.add('search-dialog');
    body.classList.add('overflow-hidden');
    input.value = '';
    matches = [];
    activeIndex = -1;
    loadIndex();
    window.setTimeout(function () {
      input.focus();
    }, 30);
  }

  function closeSearch() {
    if (!dialog) {
      return;
    }
    dialog.classList.add('hidden');
    body.classList.remove('overflow-hidden');
    if (document.activeElement && document.activeElement.blur) {
      document.activeElement.blur();
    }
  }

  document.querySelectorAll('[data-search-open]').forEach(function (button) {
    button.addEventListener('click', openSearch);
  });

  if (dialog) {
    dialog.querySelectorAll('[data-search-close]').forEach(function (button) {
      button.addEventListener('click', closeSearch);
    });
  }

  if (input) {
    input.addEventListener('input', function () {
      window.clearTimeout(debounceTimer);
      debounceTimer = window.setTimeout(runSearch, 90);
    });
  }

  if (results) {
    results.addEventListener('click', function (event) {
      var link = event.target.closest('[data-search-result]');
      if (link) {
        closeSearch();
      }
    });
  }

  document.addEventListener('keydown', function (event) {
    var isSearchShortcut = (event.key === 'k' || event.key === 'K') && (event.metaKey || event.ctrlKey);
    var isSlash = event.key === '/' && !event.metaKey && !event.ctrlKey && !event.altKey;
    var target = event.target;
    var typing = target && (target.tagName === 'INPUT' || target.tagName === 'TEXTAREA' || target.tagName === 'SELECT' || target.isContentEditable);

    if (isSearchShortcut || (isSlash && !typing)) {
      event.preventDefault();
      openSearch();
      return;
    }

    if (!dialog || dialog.classList.contains('hidden')) {
      return;
    }

    if (event.key === 'Escape') {
      event.preventDefault();
      closeSearch();
      return;
    }

    if (event.key === 'ArrowDown') {
      event.preventDefault();
      if (matches.length) {
        activeIndex = (activeIndex + 1) % matches.length;
        renderResults();
      }
      return;
    }

    if (event.key === 'ArrowUp') {
      event.preventDefault();
      if (matches.length) {
        activeIndex = (activeIndex - 1 + matches.length) % matches.length;
        renderResults();
      }
      return;
    }

    if (event.key === 'Enter' && matches.length) {
      event.preventDefault();
      var match = matches[activeIndex >= 0 ? activeIndex : 0];
      if (match) {
        window.location.href = urlFor(match.location);
      }
    }
  });

  document.addEventListener('keydown', function (event) {
    if (event.key === 'Escape' && mobileNav && !mobileNav.classList.contains('hidden')) {
      setNav(false);
    }
  });
})();
