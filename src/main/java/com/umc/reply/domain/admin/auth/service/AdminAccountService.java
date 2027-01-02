package com.umc.reply.domain.admin.auth.service;

import com.umc.reply.domain.admin.auth.entity.AdminAccount;
import com.umc.reply.domain.admin.auth.repository.AdminAccountRepository;
import com.umc.reply.global.exception.BusinessException;
import com.umc.reply.global.exception.CommonErrorCode;
import com.umc.reply.global.exception.InvalidInputException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AdminAccountService {

    public static final String ADMIN = "ROLE_ADMIN";
    public static final String TEMP_ADMIN = "ROLE_TEMP_ADMIN";

    private final AdminAccountRepository accounts;
    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    @Transactional
    public void createFirstAccount(String loginId, String password) {
        // 설정이 다른 서버가 동시에 올라와도 첫 계정은 하나만 만든다.
        jdbc.execute("LOCK TABLE admin_account IN SHARE ROW EXCLUSIVE MODE");
        if (accounts.count() != 0) {
            return;
        }
        if (loginId.isBlank()
                || !loginId.equals(loginId.trim())
                || loginId.codePointCount(0, loginId.length()) > 50
                || loginId.indexOf(0) >= 0
                || !isValidPassword(password)) {
            throw new IllegalStateException(
                    "초기 관리자 아이디(최대 50자)와 비밀번호(8자 이상, UTF-8 72바이트 이하)를 확인해 주세요.");
        }
        accounts.save(new AdminAccount(loginId, passwordEncoder.encode(password), clock.instant()));
    }

    public UserDetails loadUser(String loginId) {
        AdminAccount account =
                accounts.findByLoginId(loginId)
                        .orElseThrow(() -> new UsernameNotFoundException("관리자 로그인에 실패했습니다."));
        return User.withUsername(account.getLoginId())
                .password(account.getPasswordHash())
                .authorities(account.isTemp() ? TEMP_ADMIN : ADMIN)
                .build();
    }

    @Transactional
    public void changeTemporaryPassword(String loginId, String password) {
        AdminAccount account =
                accounts.findWithLockByLoginId(loginId)
                        .orElseThrow(() -> new BusinessException(CommonErrorCode.UNAUTHORIZED));
        if (!account.isTemp()) {
            throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
        }
        if (!isValidPassword(password)) {
            throw new InvalidInputException(
                    "newPassword", "8자 이상 입력해 주세요. 영문은 72자, 한글은 24자까지 쓸 수 있습니다.");
        }
        if (passwordEncoder.matches(password, account.getPasswordHash())) {
            throw new InvalidInputException("newPassword", "임시 비밀번호와 다른 비밀번호를 입력해 주세요.");
        }
        account.changePassword(passwordEncoder.encode(password));
    }

    private static boolean isValidPassword(String password) {
        return !password.isBlank()
                && password.codePointCount(0, password.length()) >= 8
                && password.getBytes(StandardCharsets.UTF_8).length <= 72;
    }
}
