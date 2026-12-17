// Spring Security の CSRF トークンを付けて同一オリジンの API を呼ぶ。
window.dashboardApi = async function (url, options = {}) {
    const headers = new Headers(options.headers);
    // 別タブでの再ログインやセッション更新後も、現在のセッションのトークンを使う。
    if (!/^(GET|HEAD|OPTIONS)$/i.test(options.method || "GET")) {
        const tokenResponse = await fetch(window.dashboardConfig.csrfUrl, {
            credentials: "same-origin", cache: "no-store", signal: options.signal
        });
        if (tokenResponse.redirected || tokenResponse.status === 401 || tokenResponse.status === 403) {
            throw new Error("ログインの有効期限が切れました。再読み込みしてログインしてください。");
        }
        if (!tokenResponse.ok) throw new Error("送信の準備ができませんでした。もう一度お試しください。");
        const csrf = await tokenResponse.json();
        headers.set(csrf.headerName, csrf.token);
    }
    const response = await fetch(url, { ...options, headers, credentials: "same-origin" });
    if (response.redirected || response.status === 401 || response.status === 403) {
        throw new Error("ログインの有効期限が切れました。再読み込みしてログインしてください。");
    }
    return response;
};

(() => {
    let records = new Map();
    let ready = false;
    window.recordStore = {
        async load() {
            const response = await window.dashboardApi(window.dashboardConfig.recordsUrl);
            if (!response.ok) throw new Error("記録を読み込めませんでした。再読み込みしてください。");
            const rows = await response.json();
            records = new Map(rows.map(row => [row.date, row]));
            ready = true;
        },
        read(date) {
            if (!ready) throw new Error("記録を読み込み中です。少し待ってから開き直してください。");
            return records.get(date) ?? null;
        },
        all() { return [...records.values()]; },
        async reload() {
            await this.load();
            return this.all();
        },
        async save(record) {
            if (!ready) throw new Error("記録を読み込めていないため保存できません。再読み込みしてください。");
            const response = await window.dashboardApi(window.dashboardConfig.recordsUrl, {
                method: "PUT", headers: { "Content-Type": "application/json" }, body: JSON.stringify(record)
            });
            if (!response.ok) throw new Error("保存できませんでした。日付・体重・入力内容を確認してください。");
            const saved = await response.json();
            records.set(saved.date, saved);
            return saved;
        }
    };
})();

