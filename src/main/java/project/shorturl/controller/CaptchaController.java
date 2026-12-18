package project.shorturl.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import project.shorturl.security.CaptchaService;

@RestController
@RequestMapping("/api/captcha")
public class CaptchaController {

    private final CaptchaService captcha;

    public CaptchaController(CaptchaService captcha) {
        this.captcha = captcha;
    }

    @GetMapping("/challenge")
    public CaptchaService.ChallengeResponse createChallenge() {
        return captcha.createChallenge();
    }
}
