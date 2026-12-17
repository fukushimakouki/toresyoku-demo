// 献立・種目の参考動画（YouTube）を出す部品。提案の結果・履歴の詳細・ダッシュボード・チャットで共通。
//
// data-video-kind（meal / workout）と data-video-query（献立名・種目名）を持つ要素に、
// 「参考動画を探す」ボタンと YouTube の検索リンクを出す。ボタンを押すと /api/youtube-videos で1本探す。
// JavaScript からは window.suggestionVideos.mount(要素, kind, 献立名) で同じものを出せる。
(() => {
    // true にすると、ボタンを押さなくても画面を開いた時点で探す。
    // YouTube の検索は無料枠が1日100回ほどしかないので、初期値は押したときだけにしている。
    const AUTO_SEARCH = false;

    const requests = new Map();
    const versions = new WeakMap();

    const externalLink = (text, url) => {
        const link = document.createElement("a");
        link.textContent = text;
        link.href = url;
        link.target = "_blank";
        link.rel = "noopener noreferrer";
        return link;
    };
    const formatViews = value => {
        if (!Number.isSafeInteger(value) || value < 0) return "";
        return new Intl.NumberFormat("ja-JP", { notation: "compact", maximumFractionDigits: 1 }).format(value) + "回再生";
    };
    const endpoint = () => document.querySelector('meta[name="youtube-videos-url"]')?.content || "/api/youtube-videos";

    // 同じ献立は1回だけ問い合わせる（ダッシュボードとチャットに同じ献立が並ぶことがある）。
    async function search(kind, query) {
        const key = kind + ":" + query;
        if (!requests.has(key)) {
            if (requests.size >= 64) requests.delete(requests.keys().next().value);
            const request = (async () => {
                const headers = { "Content-Type": "application/json" };
                const options = { method: "POST", headers, body: JSON.stringify({ kind, query }),
                    signal: AbortSignal.timeout(30000) };
                let response;
                if (window.dashboardApi) {
                    response = await window.dashboardApi(endpoint(), options);
                } else {
                    const token = document.querySelector('meta[name="_csrf"]');
                    const header = document.querySelector('meta[name="_csrf_header"]');
                    if (token && header) headers[header.content] = token.content;
                    response = await fetch(endpoint(), { ...options, credentials: "same-origin" });
                }
                if (!response.ok || response.redirected) throw new Error("Video search unavailable");
                return response.json();
            })();
            requests.set(key, request);
            request.catch(() => { if (requests.get(key) === request) requests.delete(key); });
        }
        return requests.get(key);
    }

    function videoCard(video) {
        // 動画 ID の形を確かめてから URL に入れる（変な値で別のページを開かせない）。
        if (!/^[A-Za-z0-9_-]{11}$/.test(video.id)) return null;
        const card = document.createElement("article");
        card.className = "suggestion-video";
        const play = document.createElement("button");
        play.type = "button";
        play.className = "suggestion-video__play";
        const thumbnail = document.createElement("img");
        thumbnail.src = `https://i.ytimg.com/vi/${video.id}/hqdefault.jpg`;
        thumbnail.alt = "";
        thumbnail.loading = "lazy";
        const label = document.createElement("span");
        label.textContent = "▶ 動画を再生";
        play.setAttribute("aria-label", `${video.title}を再生`);
        play.append(thumbnail, label);
        // 押すまで YouTube のプレーヤーは読み込まない（通信量と Cookie を抑える）。
        play.addEventListener("click", () => {
            const frame = document.createElement("iframe");
            frame.src = `https://www.youtube-nocookie.com/embed/${video.id}?playsinline=1`;
            frame.title = video.title;
            frame.allow = "accelerometer; encrypted-media; gyroscope; picture-in-picture; fullscreen";
            frame.allowFullscreen = true;
            frame.referrerPolicy = "strict-origin-when-cross-origin";
            play.replaceWith(frame);
            frame.focus();
        });
        const title = document.createElement("p");
        title.className = "suggestion-video__title";
        // 検索結果の文字列を HTML として入れない。
        title.textContent = video.title;
        const source = document.createElement("p");
        source.className = "suggestion-video__source";
        const views = formatViews(video.viewCount);
        source.textContent = `出典：YouTube ／ ${video.channel}` + (views ? ` ／ ${views}` : "");
        card.append(play, title, source,
            externalLink("YouTubeで見る ↗", `https://www.youtube.com/watch?v=${video.id}`));
        return card;
    }

    async function load(container, kind, query, version, status, list) {
        status.textContent = "関連動画を探しています…";
        try {
            const result = await search(kind, query);
            if (versions.get(container) !== version) return;
            const cards = (result.videos || []).map(videoCard).filter(Boolean);
            list.replaceChildren(...cards);
            status.textContent = cards.length
                ? (result.source === "reference" ? "参考動画です。提案と内容が異なる場合があります。"
                    : "関連度の高い動画のうち、再生回数の多いものを選びました。")
                : "デモでは動画のAPI検索は行いません。YouTubeの検索リンクを利用できます。";
        } catch {
            if (versions.get(container) === version) status.textContent = "動画を読み込めませんでした。YouTubeで探せます。";
        }
    }

    /**
     * container の中身を、その献立・種目の参考動画欄に置き換える。
     * 同じ container にあとから別の献立を mount したら、前の検索結果は捨てる。
     */
    function mount(container, kind, rawQuery, { auto = AUTO_SEARCH } = {}) {
        const query = (rawQuery || "").trim().slice(0, 160);
        const version = {};
        versions.set(container, version);
        container.replaceChildren();
        if (!query || (kind !== "meal" && kind !== "workout")) return Promise.resolve();
        container.classList.add("suggestion-videos");
        const heading = document.createElement("p");
        heading.className = "suggestion-videos__heading";
        heading.textContent = kind === "meal" ? "作り方の参考動画" : "動きの参考動画";
        const status = document.createElement("p");
        status.className = "suggestion-videos__status";
        status.setAttribute("role", "status");
        const list = document.createElement("div");
        const suffix = kind === "meal" ? " レシピ 作り方" : " 正しいやり方";
        const searchLink = externalLink("YouTubeで関連動画を探す ↗",
            "https://www.youtube.com/results?search_query=" + encodeURIComponent(query + suffix));
        if (auto) {
            container.append(heading, status, list, searchLink);
            return load(container, kind, query, version, status, list);
        }
        const button = document.createElement("button");
        button.type = "button";
        button.className = "suggestion-videos__search";
        button.textContent = "▶ 参考動画を探す";
        button.addEventListener("click", () => {
            button.remove();
            load(container, kind, query, version, status, list);
        });
        container.append(heading, button, status, list, searchLink);
        return Promise.resolve();
    }

    window.suggestionVideos = { mount };
    document.addEventListener("DOMContentLoaded", () => {
        document.querySelectorAll("[data-video-query]").forEach(container =>
            mount(container, container.dataset.videoKind, container.dataset.videoQuery));
    });
})();

