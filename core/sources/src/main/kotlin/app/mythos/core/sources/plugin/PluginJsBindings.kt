package app.mythos.core.sources.plugin

/**
 * Combined best-of-breed Nuvio JS runtime bindings:
 * - Full `NuvioTV/core/plugin/PluginRuntime.kt` polyfills (`fetch`, `cheerio`, `crypto-js`, `URL`,
 *   `URLSearchParams`, `atob`/`btoa`, `AbortController`, `require`, ES polyfills)
 * - Plus `NuvioMobile/runtime/js/JsBindings.kt` coroutine-backed non-blocking timers
 *   (`__plugin_sleep`), `TextEncoder`/`TextDecoder`, `Headers` normalization, and `onSettings()`.
 */
internal object PluginJsBindings {
    fun staticPolyfillCode(userAgent: String): String = """
        globalThis.SCRAPER_ID = __get_scraper_id();
        globalThis.SCRAPER_SETTINGS = JSON.parse(__get_scraper_settings());
        if (typeof TMDB_API_KEY === 'undefined') {
            globalThis.TMDB_API_KEY = __get_tmdb_api_key();
        }
        if (typeof globalThis.global === 'undefined') globalThis.global = globalThis;
        if (typeof globalThis.window === 'undefined') globalThis.window = globalThis;
        if (typeof globalThis.self === 'undefined') globalThis.self = globalThis;

        ${timerPolyfill()}
        ${base64Polyfill()}
        ${textCodecPolyfill()}
        ${abortControllerPolyfill()}
        ${fetchPolyfill(userAgent)}
        ${urlPolyfill()}
        ${cheerioPolyfill()}
        ${requirePolyfill()}
        ${esCompatPolyfill()}
    """.trimIndent()

    val staticCallCode: String = """
        (async function() {
            try {
                var getStreams = (typeof module !== 'undefined' && module.exports && module.exports.getStreams) || globalThis.getStreams;
                if (!getStreams) {
                    console.error("getStreams function not found on module.exports or globalThis");
                    __capture_result("[]");
                    return;
                }
                var args = JSON.parse(__get_call_args());
                var season = args.season == null ? undefined : args.season;
                var episode = args.episode == null ? undefined : args.episode;
                var result = await getStreams(args.tmdbId, args.mediaType, season, episode);
                __capture_result(JSON.stringify(result || []));
            } catch (e) {
                console.error("getStreams error:", e && e.message ? e.message : e, e && e.stack ? e.stack : "");
                __capture_result("[]");
            }
        })();
    """.trimIndent()

    val staticSettingsCallCode: String = """
        (async function() {
            try {
                var onSettings = (typeof module !== 'undefined' && module.exports && module.exports.onSettings) || globalThis.onSettings;
                if (typeof onSettings === 'function') {
                    var layout = await onSettings();
                    __capture_result(JSON.stringify(layout || []));
                } else {
                    __capture_result("[]");
                }
            } catch (e) {
                console.error("onSettings error:", e && e.message ? e.message : e);
                __capture_result("[]");
            }
        })();
    """.trimIndent()

    private fun timerPolyfill() = """
        var __plugin_timer_id = 0;
        var __plugin_timers = Object.create(null);
        function __plugin_delay_value(value, interval) {
            var duration = Number(value);
            if (!isFinite(duration) || duration < 0) duration = 0;
            duration = Math.min(Math.floor(duration), 60000);
            return interval && duration < 1 ? 1 : duration;
        }
        function __plugin_report_timer_error(error) {
            try { console.error('[PluginRuntime] Timer callback failed:', error); } catch (e) {}
        }
        if (typeof globalThis.setTimeout === 'undefined') {
            globalThis.setTimeout = function(callback, delay) {
                if (typeof callback !== 'function') throw new TypeError('Timer callback must be a function');
                var id = ++__plugin_timer_id;
                var args = Array.prototype.slice.call(arguments, 2);
                __plugin_timers[id] = true;
                __plugin_sleep(__plugin_delay_value(delay, false)).then(function() {
                    if (!__plugin_timers[id]) return;
                    delete __plugin_timers[id];
                    try { callback.apply(globalThis, args); } catch (error) { __plugin_report_timer_error(error); }
                }, function(error) {
                    delete __plugin_timers[id];
                    __plugin_report_timer_error(error);
                });
                return id;
            };
        }
        if (typeof globalThis.clearTimeout === 'undefined') {
            globalThis.clearTimeout = function(id) { delete __plugin_timers[id]; };
        }
        if (typeof globalThis.setInterval === 'undefined') {
            globalThis.setInterval = function(callback, delay) {
                if (typeof callback !== 'function') throw new TypeError('Timer callback must be a function');
                var id = ++__plugin_timer_id;
                var duration = __plugin_delay_value(delay, true);
                var args = Array.prototype.slice.call(arguments, 2);
                __plugin_timers[id] = true;
                function tick() {
                    __plugin_sleep(duration).then(function() {
                        if (!__plugin_timers[id]) return;
                        try { callback.apply(globalThis, args); } catch (error) { __plugin_report_timer_error(error); }
                        if (__plugin_timers[id]) tick();
                    }, function(error) {
                        delete __plugin_timers[id];
                        __plugin_report_timer_error(error);
                    });
                }
                tick();
                return id;
            };
        }
        if (typeof globalThis.clearInterval === 'undefined') {
            globalThis.clearInterval = function(id) { delete __plugin_timers[id]; };
        }
    """.trimIndent()

    private fun base64Polyfill() = """
        if (typeof atob === 'undefined') {
            globalThis.atob = function(input) {
                var chars = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/=';
                var str = String(input).replace(/=+$/, '');
                if (str.length % 4 === 1) throw new Error('InvalidCharacterError');
                var output = '';
                var bc = 0, bs, buffer, idx = 0;
                while ((buffer = str.charAt(idx++))) {
                    buffer = chars.indexOf(buffer);
                    if (buffer === -1) continue;
                    bs = bc % 4 ? bs * 64 + buffer : buffer;
                    if (bc++ % 4) output += String.fromCharCode(255 & (bs >> ((-2 * bc) & 6)));
                }
                return output;
            };
        }
        if (typeof btoa === 'undefined') {
            globalThis.btoa = function(input) {
                var chars = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/=';
                var str = String(input);
                var output = '';
                for (var block, charCode, idx = 0, map = chars;
                     str.charAt(idx | 0) || (map = '=', idx % 1);
                     output += map.charAt(63 & (block >> (8 - (idx % 1) * 8)))) {
                    charCode = str.charCodeAt(idx += 3 / 4);
                    if (charCode > 0xFF) throw new Error('InvalidCharacterError');
                    block = (block << 8) | charCode;
                }
                return output;
            };
        }
    """.trimIndent()

    private fun textCodecPolyfill() = """
        if (typeof TextEncoder === 'undefined') {
            globalThis.TextEncoder = function() {};
            globalThis.TextEncoder.prototype.encode = function(str) {
                str = String(str === undefined || str === null ? '' : str);
                var out = [];
                for (var i = 0; i < str.length; i++) {
                    var c = str.charCodeAt(i);
                    if (c < 0x80) {
                        out.push(c);
                    } else if (c < 0x800) {
                        out.push(0xc0 | (c >> 6), 0x80 | (c & 0x3f));
                    } else if (c >= 0xd800 && c <= 0xdbff && i + 1 < str.length) {
                        var c2 = str.charCodeAt(++i);
                        var cp = 0x10000 + (((c & 0x3ff) << 10) | (c2 & 0x3ff));
                        out.push(
                            0xf0 | (cp >> 18),
                            0x80 | ((cp >> 12) & 0x3f),
                            0x80 | ((cp >> 6) & 0x3f),
                            0x80 | (cp & 0x3f)
                        );
                    } else {
                        out.push(0xe0 | (c >> 12), 0x80 | ((c >> 6) & 0x3f), 0x80 | (c & 0x3f));
                    }
                }
                return new Uint8Array(out);
            };
        }
        if (typeof TextDecoder === 'undefined') {
            globalThis.TextDecoder = function() {};
            globalThis.TextDecoder.prototype.decode = function(input) {
                if (!input) return '';
                var bytes = input instanceof Uint8Array
                    ? input
                    : (input instanceof ArrayBuffer ? new Uint8Array(input) : new Uint8Array(input.buffer || input));
                var out = '';
                for (var i = 0; i < bytes.length; i++) {
                    var b1 = bytes[i];
                    if (b1 < 0x80) {
                        out += String.fromCharCode(b1);
                    } else if ((b1 & 0xe0) === 0xc0 && i + 1 < bytes.length) {
                        var b2 = bytes[++i] & 0x3f;
                        out += String.fromCharCode(((b1 & 0x1f) << 6) | b2);
                    } else if ((b1 & 0xf0) === 0xe0 && i + 2 < bytes.length) {
                        var b2 = bytes[++i] & 0x3f;
                        var b3 = bytes[++i] & 0x3f;
                        out += String.fromCharCode(((b1 & 0x0f) << 12) | (b2 << 6) | b3);
                    } else if ((b1 & 0xf8) === 0xf0 && i + 3 < bytes.length) {
                        var b2 = bytes[++i] & 0x3f;
                        var b3 = bytes[++i] & 0x3f;
                        var b4 = bytes[++i] & 0x3f;
                        var cp = (((b1 & 0x07) << 18) | (b2 << 12) | (b3 << 6) | b4) - 0x10000;
                        out += String.fromCharCode(0xd800 + (cp >> 10), 0xdc00 + (cp & 0x3ff));
                    }
                }
                return out;
            };
        }
    """.trimIndent()

    private fun abortControllerPolyfill() = """
        if (typeof AbortSignal === 'undefined') {
            var AbortSignal = function() { this.aborted = false; this.reason = undefined; this._listeners = []; };
            AbortSignal.prototype.addEventListener = function(type, listener) {
                if (type !== 'abort' || typeof listener !== 'function') return;
                this._listeners.push(listener);
            };
            AbortSignal.prototype.removeEventListener = function(type, listener) {
                if (type !== 'abort') return;
                this._listeners = this._listeners.filter(function(l) { return l !== listener; });
            };
            AbortSignal.prototype.dispatchEvent = function(event) {
                if (!event || event.type !== 'abort') return true;
                for (var i = 0; i < this._listeners.length; i++) {
                    try { this._listeners[i].call(this, event); } catch (e) {}
                }
                return true;
            };
            globalThis.AbortSignal = AbortSignal;
        }
        if (typeof AbortController === 'undefined') {
            var AbortController = function() { this.signal = new AbortSignal(); };
            AbortController.prototype.abort = function(reason) {
                if (this.signal.aborted) return;
                this.signal.aborted = true;
                this.signal.reason = reason;
                this.signal.dispatchEvent({ type: 'abort' });
            };
            globalThis.AbortController = AbortController;
        }
    """.trimIndent()

    private fun fetchPolyfill(userAgent: String): String {
        val escapedUa = userAgent.replace("\\", "\\\\").replace("'", "\\'")
        return """
            function __normalize_fetch_headers(headers) {
                var out = {};
                if (!headers) return out;
                if (typeof headers.forEach === 'function') {
                    headers.forEach(function(value, key) { out[key] = String(value); });
                    return out;
                }
                if (Array.isArray(headers)) {
                    headers.forEach(function(pair) {
                        if (pair && pair.length >= 2) out[pair[0]] = String(pair[1]);
                    });
                    return out;
                }
                Object.keys(headers).forEach(function(key) { out[key] = String(headers[key]); });
                return out;
            }
            function __fetch_bytes_to_base64(bytes) {
                var chars = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/';
                var out = '';
                for (var i = 0; i < bytes.length; i += 3) {
                    var a = bytes[i];
                    var hasB = i + 1 < bytes.length;
                    var hasC = i + 2 < bytes.length;
                    var b = hasB ? bytes[i + 1] : 0;
                    var c = hasC ? bytes[i + 2] : 0;
                    out += chars.charAt(a >> 2);
                    out += chars.charAt(((a & 3) << 4) | (b >> 4));
                    out += hasB ? chars.charAt(((b & 15) << 2) | (c >> 6)) : '=';
                    out += hasC ? chars.charAt(c & 63) : '=';
                }
                return out;
            }
            function __fetch_base64_to_bytes(value) {
                var binary = atob(value || '');
                var bytes = new Uint8Array(binary.length);
                for (var i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i);
                return bytes;
            }
            function __normalize_fetch_body(body) {
                if (body === undefined || body === null) return { kind: 'none', value: '' };
                if (typeof body === 'string') return { kind: 'text', value: body };
                var bytes = null;
                if (typeof ArrayBuffer !== 'undefined' && body instanceof ArrayBuffer) {
                    bytes = new Uint8Array(body);
                } else if (typeof ArrayBuffer !== 'undefined' &&
                           typeof ArrayBuffer.isView === 'function' && ArrayBuffer.isView(body)) {
                    bytes = new Uint8Array(body.buffer, body.byteOffset, body.byteLength);
                }
                if (bytes !== null) return { kind: 'base64', value: __fetch_bytes_to_base64(bytes) };
                return { kind: 'text', value: String(body) };
            }
            var fetch = async function(url, options) {
                options = options || {};
                var method = (options.method || 'GET').toUpperCase();
                var headers = __normalize_fetch_headers(options.headers);
                var body = __normalize_fetch_body(options.body);
                var signal = options.signal || null;
                var followRedirects = options.redirect !== 'manual';
                if (signal && signal.aborted) {
                    var preErr = new Error('The operation was aborted.');
                    preErr.name = 'AbortError';
                    throw preErr;
                }
                var hasUa = false;
                Object.keys(headers).forEach(function(k) {
                    if (k.toLowerCase() === 'user-agent') hasUa = true;
                });
                if (!hasUa) headers['User-Agent'] = '$escapedUa';
                var result = await __native_fetch(String(url), method, JSON.stringify(headers), body.kind, body.value, followRedirects);
                var parsed = JSON.parse(result);
                var responseBytes = __fetch_base64_to_bytes(parsed.bodyBase64);
                if (signal && signal.aborted) {
                    var postErr = new Error('The operation was aborted.');
                    postErr.name = 'AbortError';
                    throw postErr;
                }
                var responseHeaders = parsed.headers || {};
                return {
                    ok: !!parsed.ok,
                    status: parsed.status || 0,
                    statusText: parsed.statusText || '',
                    url: parsed.url || String(url),
                    headers: {
                        get: function(name) {
                            if (!name) return null;
                            return responseHeaders[String(name).toLowerCase()] || null;
                        },
                        has: function(name) {
                            if (!name) return false;
                            return responseHeaders.hasOwnProperty(String(name).toLowerCase());
                        },
                        forEach: function(cb) {
                            Object.keys(responseHeaders).forEach(function(k) { cb(responseHeaders[k], k, this); });
                        }
                    },
                    arrayBuffer: function() {
                        var copy = new Uint8Array(responseBytes.length);
                        copy.set(responseBytes);
                        return Promise.resolve(copy.buffer);
                    },
                    text: function() { return Promise.resolve(parsed.body || ''); },
                    json: function() {
                        try {
                            if (parsed.body === null || parsed.body === undefined || parsed.body === '') {
                                return Promise.resolve(null);
                            }
                            return Promise.resolve(JSON.parse(parsed.body));
                        } catch (e) {
                            console.error('fetch.json parse error:', e && e.message ? e.message : e);
                            return Promise.resolve(null);
                        }
                    }
                };
            };
        """.trimIndent()
    }

    private fun urlPolyfill() = """
        var URLSearchParams = function(init) {
            this._params = {};
            var self = this;
            if (init && typeof init === 'object' && !Array.isArray(init)) {
                Object.keys(init).forEach(function(key) { self._params[key] = String(init[key]); });
            } else if (typeof init === 'string') {
                init.replace(/^\?/, '').split('&').forEach(function(pair) {
                    var idx = pair.indexOf('=');
                    var rawK = idx >= 0 ? pair.slice(0, idx) : pair;
                    var rawV = idx >= 0 ? pair.slice(idx + 1) : '';
                    if (rawK) {
                        self._params[decodeURIComponent(rawK.replace(/\+/g, ' '))] =
                            decodeURIComponent(rawV.replace(/\+/g, ' '));
                    }
                });
            }
        };
        URLSearchParams.prototype.toString = function() {
            var self = this;
            return Object.keys(this._params).map(function(key) {
                return encodeURIComponent(key) + '=' + encodeURIComponent(self._params[key]);
            }).join('&');
        };
        URLSearchParams.prototype.get = function(key) { return this._params.hasOwnProperty(key) ? this._params[key] : null; };
        URLSearchParams.prototype.set = function(key, value) { this._params[key] = String(value); };
        URLSearchParams.prototype.append = function(key, value) { this._params[key] = String(value); };
        URLSearchParams.prototype.has = function(key) { return this._params.hasOwnProperty(key); };
        URLSearchParams.prototype.delete = function(key) { delete this._params[key]; };
        URLSearchParams.prototype.keys = function() { return Object.keys(this._params); };
        URLSearchParams.prototype.values = function() {
            var self = this;
            return Object.keys(this._params).map(function(k) { return self._params[k]; });
        };
        URLSearchParams.prototype.entries = function() {
            var self = this;
            return Object.keys(this._params).map(function(k) { return [k, self._params[k]]; });
        };
        URLSearchParams.prototype.forEach = function(cb) {
            var self = this;
            Object.keys(this._params).forEach(function(k) { cb(self._params[k], k, self); });
        };
        URLSearchParams.prototype.getAll = function(key) { return this._params.hasOwnProperty(key) ? [this._params[key]] : []; };
        URLSearchParams.prototype.sort = function() {
            var sorted = {};
            var self = this;
            Object.keys(this._params).sort().forEach(function(k) { sorted[k] = self._params[k]; });
            this._params = sorted;
        };

        var URL = function(urlString, base) {
            var fullUrl = String(urlString || '');
            if (base && !/^https?:\/\//i.test(fullUrl)) {
                var b = typeof base === 'string' ? base : base.href;
                if (fullUrl.charAt(0) === '/') {
                    var m = b.match(/^(https?:\/\/[^\/]+)/);
                    fullUrl = m ? m[1] + fullUrl : fullUrl;
                } else {
                    fullUrl = b.replace(/\/[^\/]*$/, '/') + fullUrl;
                }
            }
            var data = JSON.parse(__parse_url(fullUrl));
            this.href = fullUrl;
            this.protocol = data.protocol;
            this.host = data.host;
            this.hostname = data.hostname;
            this.port = data.port;
            this.pathname = data.pathname;
            this.search = data.search;
            this.hash = data.hash;
            this.origin = data.protocol ? (data.protocol + '//' + data.host) : '';
            this.searchParams = new URLSearchParams(data.search || '');
        };
        URL.prototype.toString = function() { return this.href; };
    """.trimIndent()

    private fun cheerioPolyfill() = """
        var cheerio = {
            load: function(html) {
                var docId = __cheerio_load(String(html || ''));
                var $ = function(selector, context) {
                    if (selector && selector._elementIds) return selector;
                    if (context && context._elementIds && context._elementIds.length > 0) {
                        var allIds = [];
                        for (var i = 0; i < context._elementIds.length; i++) {
                            allIds = allIds.concat(JSON.parse(__cheerio_find(docId, context._elementIds[i], String(selector || ''))));
                        }
                        return createCheerioWrapperFromIds(docId, allIds);
                    }
                    return createCheerioWrapperFromIds(
                        docId,
                        typeof selector === 'string' ? JSON.parse(__cheerio_select(docId, selector)) : []
                    );
                };
                $.html = function(el) {
                    if (el && el._elementIds && el._elementIds.length > 0) {
                        return __cheerio_html(docId, el._elementIds[0]);
                    }
                    return __cheerio_html(docId, '');
                };
                return $;
            }
        };

        function createCheerioWrapperFromIds(docId, ids) {
            var wrapper = {
                _docId: docId,
                _elementIds: ids,
                length: ids.length,
                each: function(cb) {
                    for (var i = 0; i < ids.length; i++) {
                        var el = createCheerioWrapperFromIds(docId, [ids[i]]);
                        if (cb.call(el, i, el) === false) break;
                    }
                    return wrapper;
                },
                find: function(sel) {
                    var allIds = [];
                    for (var i = 0; i < ids.length; i++) {
                        allIds = allIds.concat(JSON.parse(__cheerio_find(docId, ids[i], String(sel || ''))));
                    }
                    return createCheerioWrapperFromIds(docId, allIds);
                },
                text: function() { return ids.length === 0 ? '' : __cheerio_text(docId, ids.join(',')); },
                html: function() { return ids.length === 0 ? '' : __cheerio_inner_html(docId, ids[0]); },
                attr: function(name) {
                    if (ids.length === 0) return undefined;
                    var val = __cheerio_attr(docId, ids[0], String(name || ''));
                    return val === '__UNDEFINED__' ? undefined : val;
                },
                data: function(name) { return wrapper.attr('data-' + name); },
                val: function() { return wrapper.attr('value') || ''; },
                hasClass: function(cls) {
                    var c = wrapper.attr('class') || '';
                    return (' ' + c + ' ').indexOf(' ' + cls + ' ') >= 0;
                },
                first: function() { return createCheerioWrapperFromIds(docId, ids.length > 0 ? [ids[0]] : []); },
                last: function() { return createCheerioWrapperFromIds(docId, ids.length > 0 ? [ids[ids.length - 1]] : []); },
                next: function() {
                    var out = [];
                    for (var i = 0; i < ids.length; i++) {
                        var n = __cheerio_next(docId, ids[i]);
                        if (n && n !== '__NONE__') out.push(n);
                    }
                    return createCheerioWrapperFromIds(docId, out);
                },
                prev: function() {
                    var out = [];
                    for (var i = 0; i < ids.length; i++) {
                        var p = __cheerio_prev(docId, ids[i]);
                        if (p && p !== '__NONE__') out.push(p);
                    }
                    return createCheerioWrapperFromIds(docId, out);
                },
                parent: function() {
                    var out = [];
                    for (var i = 0; i < ids.length; i++) {
                        var p = __cheerio_parent(docId, ids[i]);
                        if (p && p !== '__NONE__') out.push(p);
                    }
                    return createCheerioWrapperFromIds(docId, out);
                },
                eq: function(idx) {
                    var i = idx < 0 ? ids.length + idx : idx;
                    return createCheerioWrapperFromIds(docId, (i >= 0 && i < ids.length) ? [ids[i]] : []);
                },
                get: function(idx) {
                    if (typeof idx === 'number') {
                        var i = idx < 0 ? ids.length + idx : idx;
                        return (i >= 0 && i < ids.length) ? createCheerioWrapperFromIds(docId, [ids[i]]) : undefined;
                    }
                    return ids.map(function(id) { return createCheerioWrapperFromIds(docId, [id]); });
                },
                map: function(cb) {
                    var results = [];
                    for (var i = 0; i < ids.length; i++) {
                        var el = createCheerioWrapperFromIds(docId, [ids[i]]);
                        var r = cb.call(el, i, el);
                        if (r !== undefined && r !== null) results.push(r);
                    }
                    return {
                        length: results.length,
                        get: function(idx) { return typeof idx === 'number' ? results[idx] : results; },
                        toArray: function() { return results; }
                    };
                },
                filter: function(selOrFn) {
                    if (typeof selOrFn === 'function') {
                        var filtered = [];
                        for (var i = 0; i < ids.length; i++) {
                            var el = createCheerioWrapperFromIds(docId, [ids[i]]);
                            if (selOrFn.call(el, i, el)) filtered.push(ids[i]);
                        }
                        return createCheerioWrapperFromIds(docId, filtered);
                    }
                    return wrapper;
                },
                children: function(sel) { return wrapper.find(sel || '*'); },
                toArray: function() {
                    return ids.map(function(id) { return createCheerioWrapperFromIds(docId, [id]); });
                }
            };
            return wrapper;
        }
    """.trimIndent()

    private fun requirePolyfill() = """
        var require = function(moduleName) {
            if (moduleName === 'cheerio' || moduleName === 'cheerio-without-node-native' || moduleName === 'react-native-cheerio') {
                return cheerio;
            }
            if (moduleName === 'crypto-js') {
                if (globalThis.CryptoJS) return globalThis.CryptoJS;
                throw new Error("Module 'crypto-js' failed to load");
            }
            throw new Error("Module '" + moduleName + "' is not available");
        };
    """.trimIndent()

    private fun esCompatPolyfill() = """
        if (!Array.prototype.flat) {
            Array.prototype.flat = function(depth) {
                depth = depth === undefined ? 1 : Math.floor(depth);
                if (depth < 1) return Array.prototype.slice.call(this);
                return (function flatten(arr, d) {
                    return d > 0
                        ? arr.reduce(function(acc, val) {
                            return acc.concat(Array.isArray(val) ? flatten(val, d - 1) : val);
                        }, [])
                        : arr.slice();
                })(this, depth);
            };
        }
        if (!Array.prototype.flatMap) {
            Array.prototype.flatMap = function(cb, thisArg) { return this.map(cb, thisArg).flat(); };
        }
        if (!Object.entries) {
            Object.entries = function(obj) {
                var result = [];
                for (var key in obj) {
                    if (Object.prototype.hasOwnProperty.call(obj, key)) result.push([key, obj[key]]);
                }
                return result;
            };
        }
        if (!Object.fromEntries) {
            Object.fromEntries = function(entries) {
                var result = {};
                for (var i = 0; i < entries.length; i++) result[entries[i][0]] = entries[i][1];
                return result;
            };
        }
        if (!String.prototype.replaceAll) {
            String.prototype.replaceAll = function(search, replace) {
                if (search instanceof RegExp) {
                    if (!search.global) throw new TypeError('replaceAll must be called with a global RegExp');
                    return this.replace(search, replace);
                }
                return this.split(search).join(replace);
            };
        }
    """.trimIndent()
}
