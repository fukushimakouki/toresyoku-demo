const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

function element(tag = 'div') {
    return { tag, children: [], dataset: {}, classList: { add() {} },
        append(...children) { this.children.push(...children); },
        replaceChildren(...children) { this.children = children; },
        setAttribute(name, value) { this[name] = value; },
        addEventListener(_name, fn) { this.click = fn; },
        remove() { this.removed = true; },
        replaceWith(child) { this.replacement = child; }, focus() {} };
}
function setup(api, slots = []) {
    let ready;
    const document = { createElement: element, querySelectorAll: () => slots,
        querySelector: selector => ({ content: selector.includes('youtube') ? '/api/youtube-videos' : 'csrf-token' }),
        addEventListener(_name, callback) { ready = callback; } };
    const window = { dashboardApi: api };
    vm.runInNewContext(fs.readFileSync(path.join(__dirname, '../../main/resources/static/js/suggestion-videos.js'), 'utf8'),
        { document, window, AbortSignal });
    ready();
    return window.suggestionVideos;
}
const response = videos => ({ ok: true, json: async () => ({ videos, source: 'youtube' }) });
const video = { id: 'abcdefghijk', title: '<script>bad()</script>', channel: 'Example', viewCount: 1234567 };
const flush = async () => { for (let i = 0; i < 10; i++) await Promise.resolve(); };

test('nothing is searched until the button is pressed', async () => {
    let calls = 0;
    const slot = element();
    slot.dataset = { videoKind: 'workout', videoQuery: 'スクワット' };
    setup(async () => { calls++; return response([video]); }, [slot]);
    // 見出し・ボタン・状態・一覧・検索リンク
    assert.equal(slot.children.length, 5);
    const button = slot.children[1];
    assert.equal(button.tag, 'button');
    assert.equal(calls, 0);
    button.click();
    await flush();
    assert.equal(calls, 1);
    assert.equal(button.removed, true);
    assert.equal(slot.children[3].children.length, 1);
});

test('video URLs use validated IDs and iframe is created only after a click', async () => {
    let calls = 0;
    const { mount } = setup(async () => { calls++; return response([video, { ...video, id: '../bad' }]); });
    const first = element(), second = element();
    await Promise.all([mount(first, 'meal', '野菜スープ', { auto: true }), mount(second, 'meal', '野菜スープ', { auto: true })]);
    assert.equal(calls, 1);
    const cards = first.children[2].children;
    assert.equal(cards.length, 1);
    assert.equal(cards[0].children[1].textContent, video.title);
    assert.match(cards[0].children[2].textContent, /回再生/);
    const play = cards[0].children[0];
    assert.equal(play.tag, 'button');
    assert.equal(play.replacement, undefined);
    play.click();
    assert.equal(play.replacement.tag, 'iframe');
    assert.equal(play.replacement.src, 'https://www.youtube-nocookie.com/embed/abcdefghijk?playsinline=1');
    assert.equal(play.replacement.referrerPolicy, 'strict-origin-when-cross-origin');
});

test('a late result cannot overwrite a newer suggestion', async () => {
    let completeOld;
    const { mount } = setup((_url, options) => JSON.parse(options.body).query === 'old'
        ? new Promise(resolve => { completeOld = resolve; }) : Promise.resolve(response([])));
    const container = element();
    const old = mount(container, 'meal', 'old', { auto: true });
    await mount(container, 'meal', 'new', { auto: true });
    completeOld(response([video]));
    await old;
    assert.equal(container.children[2].children.length, 0);
    assert.match(container.children[3].href, /new/);
});

test('search failure keeps a usable encoded YouTube link', async () => {
    const { mount } = setup(async () => { throw new Error('offline'); });
    const container = element();
    await mount(container, 'workout', 'スクワット & test', { auto: true });
    assert.match(container.children[1].textContent, /読み込めません/);
    assert.equal(container.children[3].rel, 'noopener noreferrer');
    assert.match(container.children[3].href, /%26/);
});

test('empty menus and unknown kinds show nothing', async () => {
    let calls = 0;
    const { mount } = setup(async () => { calls++; return response([video]); });
    const empty = element(), unknown = element();
    await mount(empty, 'meal', '   ', { auto: true });
    await mount(unknown, 'snack', 'おにぎり', { auto: true });
    assert.equal(empty.children.length, 0);
    assert.equal(unknown.children.length, 0);
    assert.equal(calls, 0);
});

