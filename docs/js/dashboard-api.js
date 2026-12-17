// デモ版: 通信先だけローカルの API 互換アダプターに差し替え。
window.dashboardApi = window.ToresyokuDemo.request;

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

