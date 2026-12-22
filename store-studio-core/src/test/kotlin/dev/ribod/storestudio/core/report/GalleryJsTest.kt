package dev.ribod.storestudio.core.report

import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class GalleryJsTest {

    private fun hasNode(): Boolean = runCatching {
        ProcessBuilder("node", "--version").start().waitFor() == 0
    }.getOrDefault(false)

    @Test
    fun galleryJsHandlesThemeFiltersSearchLocaleLightboxAndTabs() {
        assumeTrue("node is required to test gallery.js", hasNode())

        val scriptStream = GalleryJsTest::class.java.getResourceAsStream(
            "/dev/ribod/storestudio/core/report/gallery.js",
        ) ?: error("gallery.js resource not found on classpath")
        val galleryJs = scriptStream.bufferedReader().use { it.readText() }

        val tempDir = kotlin.io.path.createTempDirectory("gallery-js-test").toFile()
        try {
            File(tempDir, "gallery.js").writeText(galleryJs)
            val harness = File(tempDir, "test.js")
            harness.writeText(
                """
                const assert = require('assert');
                const fs = require('fs');
                const vm = require('vm');
                const path = require('path');

                function makeEl(tag, attrs = {}, text = '') {
                  const classes = new Set();
                  const listeners = {};
                  const el = {
                    tagName: tag.toUpperCase(),
                    attrs: { ...attrs },
                    style: {},
                    textContent: text,
                    value: attrs.value || '',
                    options: [],
                    _selectedIndex: 0,
                    get selectedIndex() { return el._selectedIndex; },
                    set selectedIndex(idx) {
                      el._selectedIndex = idx;
                      if (el.options[idx] && 'value' in el.options[idx]) {
                        el.value = el.options[idx].value;
                      }
                    },
                    href: '',
                    src: '',
                    children: [],
                    classList: {
                      add: (c) => classes.add(c),
                      remove: (c) => classes.delete(c),
                      contains: (c) => classes.has(c),
                    },
                    getAttribute: (k) => (k in el.attrs ? el.attrs[k] : null),
                    setAttribute: (k, v) => { el.attrs[k] = String(v); },
                    addEventListener: (type, fn) => { (listeners[type] ||= []).push(fn); },
                    dispatch: (type, ev = {}) => {
                      (listeners[type] || []).forEach((fn) => fn({ target: el, ...ev }));
                    },
                    querySelector: () => null,
                    replaceChildren: (...nodes) => { el.children = nodes; },
                  };
                  return el;
                }

                const docEl = makeEl('html');
                const themeToggle = makeEl('button', { id: 'theme-toggle' });
                const catalogData = makeEl('script', { id: 'store-catalog-data' }, JSON.stringify({
                  'en-US': { labels: { screenshots: 'Screenshots' } },
                  'es-MX': { labels: { screenshots: 'Capturas' } },
                }));
                const metaData = makeEl('script', { id: 'store-metadata-data' }, JSON.stringify({
                  'en-US': { title: 'Hello App' },
                  'es-MX': { title: 'Hola App' },
                }));

                const card1 = makeEl('div', {
                  'data-store': 'PLAY_STORE', 'data-device': 'PHONE', 'data-locale': 'en-US',
                  'data-slot-key': 'PLAY_STORE/PHONE/en-US/home', 'data-id': 'home',
                  'data-uri': 'data:image/png;base64,AAA', 'data-fullres': 'a.png',
                  'data-dims': '1080x1920', 'data-format': 'PNG',
                  'data-sha': 'sha1', 'data-phash': 'ph1',
                });
                const card2 = makeEl('div', {
                  'data-store': 'APP_STORE', 'data-device': 'IPAD_13', 'data-locale': 'es-MX',
                  'data-slot-key': 'APP_STORE/IPAD_13/es-MX/detail', 'data-id': 'detail',
                  'data-uri': 'data:image/png;base64,BBB', 'data-fullres': 'b.png',
                  'data-dims': '2048x2732', 'data-format': 'PNG',
                  'data-sha': 'sha2', 'data-phash': 'ph2',
                });

                const playPill = makeEl('button', { 'data-val': 'PLAY_STORE' });
                const allStorePill = makeEl('button', { 'data-val': 'ALL' });
                const ipadPill = makeEl('button', { 'data-val': 'IPAD_13' });
                const allDevicePill = makeEl('button', { 'data-val': 'ALL' });
                const searchInput = makeEl('input', { id: 'search-input' });
                const localeSelect = makeEl('select', { id: 'locale-select', value: 'ALL' });
                localeSelect.options = [{ value: 'ALL' }, { value: 'en-US' }, { value: 'es-MX' }];
                const previewLocaleSelect = makeEl('select', { id: 'preview-section-locale', value: 'ALL' });
                const i18nEl = makeEl('span', { 'data-i18n': 'labels.screenshots' }, 'Screenshots');
                const metaEl = makeEl('span', { 'data-meta': 'title' }, 'Default');
                const modal = makeEl('div', { id: 'lightbox-modal' });
                const modalImg = makeEl('img', { id: 'modal-img' });
                const modalSlot = makeEl('span', { id: 'modal-slot' });
                const modalTarget = makeEl('span', { id: 'modal-target' });
                const modalLocale = makeEl('span', { id: 'modal-locale' });
                const modalDims = makeEl('span', { id: 'modal-dims' });
                const modalFormat = makeEl('span', { id: 'modal-format' });
                const modalSha = makeEl('span', { id: 'modal-sha' });
                const modalPhash = makeEl('span', { id: 'modal-phash' });
                const modalLink = makeEl('a', { id: 'modal-fullres-link' });
                const modalClose = makeEl('button', { id: 'modal-close' });
                const previewTab = makeEl('button', { 'data-view': 'preview' });
                const galleryTab = makeEl('button', { 'data-view': 'gallery' });
                const gallerySection = makeEl('div', { id: 'gallery-section' });
                const previewSection = makeEl('div', { id: 'preview-section' });
                const appleTab = makeEl('button', { 'data-store-target': 'APP_STORE' });
                const playMockup = makeEl('div', { id: 'play-mockup' });
                const appleMockup = makeEl('div', { id: 'apple-mockup' });

                const byId = {
                  'theme-toggle': themeToggle,
                  'store-catalog-data': catalogData,
                  'store-metadata-data': metaData,
                  'locale-select': localeSelect,
                  'preview-section-locale': previewLocaleSelect,
                  'search-input': searchInput,
                  'lightbox-modal': modal,
                  'modal-img': modalImg,
                  'modal-slot': modalSlot,
                  'modal-target': modalTarget,
                  'modal-locale': modalLocale,
                  'modal-dims': modalDims,
                  'modal-format': modalFormat,
                  'modal-sha': modalSha,
                  'modal-phash': modalPhash,
                  'modal-fullres-link': modalLink,
                  'modal-close': modalClose,
                  'gallery-section': gallerySection,
                  'preview-section': previewSection,
                  'play-mockup': playMockup,
                  'apple-mockup': appleMockup,
                };
                const bySelector = {
                  '.asset-card': [card1, card2],
                  '.store-filter-pill': [playPill, allStorePill],
                  '.device-filter-pill': [ipadPill, allDevicePill],
                  '.view-tab': [previewTab, galleryTab],
                  '.store-btn': [appleTab],
                  '[data-i18n]': [i18nEl],
                  '[data-meta]': [metaEl],
                };
                const storage = {};
                const winListeners = {};

                const context = {
                  document: {
                    documentElement: docEl,
                    getElementById: (id) => byId[id] || null,
                    querySelectorAll: (sel) => bySelector[sel] || [],
                    createTextNode: (t) => ({ textContent: t }),
                  },
                  window: {
                    matchMedia: () => ({ matches: false }),
                    addEventListener: (t, fn) => { (winListeners[t] ||= []).push(fn); },
                  },
                  localStorage: {
                    getItem: (k) => (k in storage ? storage[k] : null),
                    setItem: (k, v) => { storage[k] = String(v); },
                  },
                };

                const src = fs.readFileSync(path.join(__dirname, 'gallery.js'), 'utf8');
                vm.runInNewContext(src, context);

                // Theme toggle
                assert.strictEqual(docEl.getAttribute('data-theme'), 'dark');
                themeToggle.dispatch('click');
                assert.strictEqual(docEl.getAttribute('data-theme'), 'light');
                assert.strictEqual(storage['store-studio-theme'], 'light');

                // Auto-selected first locale (en-US)
                assert.strictEqual(card1.style.display, 'flex');
                assert.strictEqual(card2.style.display, 'none');
                assert.strictEqual(i18nEl.textContent, 'Screenshots');
                assert.strictEqual(metaEl.textContent, 'Hello App');

                // Locale switch to es-MX
                localeSelect.value = 'es-MX';
                localeSelect.dispatch('change');
                assert.strictEqual(card1.style.display, 'none');
                assert.strictEqual(card2.style.display, 'flex');
                assert.strictEqual(i18nEl.textContent, 'Capturas');
                assert.strictEqual(metaEl.textContent, 'Hola App');

                // Store + device filters
                localeSelect.value = 'ALL';
                localeSelect.dispatch('change');
                assert.strictEqual(card1.style.display, 'flex');
                assert.strictEqual(card2.style.display, 'flex');
                playPill.dispatch('click');
                assert.strictEqual(card1.style.display, 'flex');
                assert.strictEqual(card2.style.display, 'none');
                allStorePill.dispatch('click');
                ipadPill.dispatch('click');
                assert.strictEqual(card1.style.display, 'none');
                assert.strictEqual(card2.style.display, 'flex');
                allDevicePill.dispatch('click');

                // Search filter
                searchInput.value = 'home';
                searchInput.dispatch('input');
                assert.strictEqual(card1.style.display, 'flex');
                assert.strictEqual(card2.style.display, 'none');

                // Lightbox open, Escape close, button close
                card1.dispatch('click');
                assert.strictEqual(modal.classList.contains('active'), true);
                assert.strictEqual(modalSlot.textContent, 'PLAY_STORE/PHONE/en-US/home');
                assert.strictEqual(modalImg.src, 'data:image/png;base64,AAA');
                (winListeners['keydown'] || []).forEach((fn) => fn({ key: 'Escape' }));
                assert.strictEqual(modal.classList.contains('active'), false);
                card1.dispatch('click');
                modalClose.dispatch('click');
                assert.strictEqual(modal.classList.contains('active'), false);

                // View tabs & store tabs
                previewTab.dispatch('click');
                assert.strictEqual(gallerySection.style.display, 'none');
                assert.strictEqual(previewSection.style.display, 'block');
                appleTab.dispatch('click');
                assert.strictEqual(playMockup.style.display, 'none');
                assert.strictEqual(appleMockup.style.display, 'block');
                galleryTab.dispatch('click');
                assert.strictEqual(gallerySection.style.display, 'block');
                assert.strictEqual(previewSection.style.display, 'none');
                console.log('OK');
                """.trimIndent(),
            )

            val process = ProcessBuilder("node", harness.absolutePath)
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().readText()
            val exitCode = process.waitFor()
            assertEquals("gallery.js test failed:\n$output", 0, exitCode)
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
