package com.example.toresyoku.controller;

import java.nio.charset.StandardCharsets;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Controller;
import org.springframework.validation.BindingResult;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;

import com.example.toresyoku.dto.SignupForm;
import com.example.toresyoku.service.UserService;

/** ログイン画面の表示と、会員登録。ログイン処理自体は Spring Security が行う。 */
@Controller
public class AuthController {

    private static final Logger log = LoggerFactory.getLogger(AuthController.class);

    private final UserService userService;

    public AuthController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/login")
    public String login() {
        return "login";
    }

    @GetMapping("/signup")
    public String signupForm(@ModelAttribute("form") SignupForm form) {
        return "signup";
    }

    @PostMapping("/signup")
    public String signup(
            @Validated @ModelAttribute("form") SignupForm form,
            BindingResult bindingResult) {

        if (!form.passwordMatches()) {
            bindingResult.rejectValue("passwordConfirm", "mismatch", "パスワードが一致しません");
        }
        if (form.getPassword() != null && form.getPassword().getBytes(StandardCharsets.UTF_8).length > 72) {
            bindingResult.rejectValue("password", "byteLength",
                    "パスワードは72バイト以内で入力してください（日本語は24文字が目安です）");
        }
        if (!bindingResult.hasFieldErrors("loginId") && userService.isLoginIdTaken(form.getLoginId())) {
            bindingResult.rejectValue("loginId", "duplicate", "このログインIDは既に使われています");
        }
        if (bindingResult.hasErrors()) {
            return "signup";
        }

        try {
            userService.register(form);
        } catch (DuplicateKeyException e) {
            // 重複チェックの直後に同じIDで登録された場合。一意制約が最後の砦になる。
            bindingResult.rejectValue("loginId", "duplicate", "このログインIDは既に使われています");
            return "signup";
        }
        log.info("新規登録: loginId={}", form.getLoginId());

        // 登録直後は自動ログインせず、作ったIDでログインしてもらう。
        return "redirect:/login?signedUp";
    }
}

