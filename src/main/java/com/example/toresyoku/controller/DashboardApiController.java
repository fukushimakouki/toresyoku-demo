package com.example.toresyoku.controller;

import java.util.List;
import java.util.Map;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.toresyoku.dto.DailyRecord;
import com.example.toresyoku.security.LoginUser;
import com.example.toresyoku.service.DashboardRecordService;

/**
 * ダッシュボードの JavaScript が呼ぶ API。どれもログイン中の本人の記録だけを読み書きする。
 *
 * <p>POST / PUT には CSRF トークンが要る。画面側は保存の直前に /api/csrf で取り直してから送る
 * （別タブでログインし直してトークンが変わっていても保存できるように）。
 * プロフィールの読み書きは {@link DashboardProfileController}（/api/dashboard-profile）に一本化している。
 */
@RestController
@RequestMapping("/api")
public class DashboardApiController {

    private final DashboardRecordService recordService;

    public DashboardApiController(DashboardRecordService recordService) {
        this.recordService = recordService;
    }

    /** 全期間の記録を日付ごとに。 */
    @GetMapping("/records")
    public List<DailyRecord> records(@AuthenticationPrincipal LoginUser loginUser) {
        return recordService.all(loginUser.getId());
    }

    /** 1日分をまるごと保存して、保存後のその日の記録を返す。 */
    @PutMapping("/records")
    public DailyRecord save(@AuthenticationPrincipal LoginUser loginUser, @Validated @RequestBody DailyRecord day) {
        return recordService.save(loginUser.getId(), day);
    }

    /** 今のセッションの CSRF トークン。キャッシュさせない。 */
    @GetMapping("/csrf")
    public ResponseEntity<Map<String, String>> csrf(CsrfToken csrf) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(Map.of("headerName", csrf.getHeaderName(), "token", csrf.getToken()));
    }
}

