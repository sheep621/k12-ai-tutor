package com.edu.k12tutor.service;

import com.edu.k12tutor.common.BizException;
import com.edu.k12tutor.dto.UserInfoDTO;
import com.edu.k12tutor.dto.UserLoginReq;
import com.edu.k12tutor.dto.UserRegisterReq;
import com.edu.k12tutor.entity.User;
import com.edu.k12tutor.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import jakarta.annotation.PostConstruct;
import javax.sql.DataSource;
import org.springframework.stereotype.Service;

import java.sql.Connection;
import java.sql.Statement;
import java.util.Set;
import java.util.UUID;

/**
 * ============================================================
 * 用户服务
 * ------------------------------------------------------------
 * 职责: 注册 / 登录 / 修改学段 / 查询用户信息
 * 说明: 演示项目使用明文密码与简单 UUID token, 生产环境需
 *       替换为加密存储 + JWT。
 * ============================================================
 */
@Service
@RequiredArgsConstructor
public class UserService {

    private final UserMapper userMapper;
    private final DataSource dataSource;

    private static final Set<String> TEXTBOOK_EDITIONS = Set.of("人教版教材", "浙教版教材", "苏科版教材");

    @PostConstruct
    public void ensureRegistrationColumns() {
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            try { statement.execute("ALTER TABLE `user` ADD COLUMN grade INT NULL AFTER stage"); } catch (Exception ignored) { }
            try { statement.execute("ALTER TABLE `user` ADD COLUMN textbook VARCHAR(64) NOT NULL DEFAULT '人教版教材' AFTER grade"); } catch (Exception ignored) { }
            statement.execute("UPDATE `user` SET grade = CASE stage WHEN 1 THEN 1 WHEN 2 THEN 4 WHEN 4 THEN 10 ELSE 7 END WHERE grade IS NULL");
        } catch (Exception e) {
            throw new IllegalStateException("初始化用户年级和教材字段失败", e);
        }
    }

    /**
     * 注册新用户
     *
     * @return 新用户ID
     */
    public Long register(UserRegisterReq req) {
        if (req.getUsername() == null || req.getUsername().isBlank()) {
            throw new BizException("用户名不能为空");
        }
        if (req.getPassword() == null || req.getPassword().isBlank()) {
            throw new BizException("密码不能为空");
        }
        // 用户名唯一性校验
        if (userMapper.selectByUsername(req.getUsername()) != null) {
            throw new BizException("用户名已被占用");
        }
        User user = new User();
        user.setUsername(req.getUsername());
        user.setPassword(req.getPassword());
        user.setNickname(req.getNickname() == null ? req.getUsername() : req.getNickname());
        int grade = normalizeGrade(req.getGrade(), req.getStage());
        String textbook = normalizeEdition(req.getTextbook());
        user.setGrade(grade);
        user.setTextbook(textbook);
        user.setStage(stageFromGrade(grade));
        userMapper.insert(user);
        return user.getId();
    }

    /**
     * 登录: 校验用户名密码, 返回用户信息 + 演示 token
     */
    public UserInfoDTO login(UserLoginReq req) {
        User user = userMapper.selectByUsername(req.getUsername());
        if (user == null || !user.getPassword().equals(req.getPassword())) {
            throw new BizException("用户名或密码错误");
        }
        UserInfoDTO dto = toDTO(user);
        // 演示用简单令牌(未做服务端校验)
        dto.setToken(UUID.randomUUID().toString().replace("-", ""));
        return dto;
    }

    /**
     * 修改学段(1-4), 前端切换主题与首页布局的依据
     */
    public boolean updateStage(Long userId, Integer stage) {
        if (stage == null || stage < 1 || stage > 4) {
            throw new BizException("学段取值必须为 1-4");
        }
        return userMapper.updateStage(userId, stage, canonicalGrade(stage)) > 0;
    }

    /** 更新注册年级，并同步到该年级所属学段。 */
    public UserInfoDTO updateGrade(Long userId, Integer grade) {
        if (userId == null) throw new BizException("用户不能为空");
        if (grade == null || grade < 1 || grade > 12) {
            throw new BizException("年级取值必须为 1-12");
        }
        if (userMapper.updateGrade(userId, stageFromGrade(grade), grade) <= 0) {
            throw new BizException("用户不存在");
        }
        return getInfo(userId);
    }

    /** 更新年级与教材，年级变化时同步所属学段。 */
    public UserInfoDTO updateProfile(Long userId, Integer grade, String textbook) {
        if (userId == null) throw new BizException("用户不能为空");
        if (grade == null || grade < 1 || grade > 12) {
            throw new BizException("年级取值必须为 1-12");
        }
        String normalizedTextbook = normalizeEdition(textbook);
        if (userMapper.updateProfile(userId, stageFromGrade(grade), grade, normalizedTextbook) <= 0) {
            throw new BizException("用户不存在");
        }
        return getInfo(userId);
    }

    /**
     * 查询用户信息(含积分与等级)
     */
    public UserInfoDTO getInfo(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException("用户不存在");
        }
        return toDTO(user);
    }

    /**
     * 实体 -> DTO 转换(不含 token)
     */
    private UserInfoDTO toDTO(User user) {
        UserInfoDTO dto = new UserInfoDTO();
        dto.setUserId(user.getId());
        dto.setUsername(user.getUsername());
        dto.setNickname(user.getNickname());
        dto.setStage(user.getStage());
        dto.setGrade(user.getGrade() == null ? gradeFromStage(user.getStage()) : user.getGrade());
        dto.setTextbook(normalizeEdition(user.getTextbook()));
        dto.setAvatar(user.getAvatar());
        dto.setPoints(user.getPoints());
        dto.setLevel(user.getLevel());
        return dto;
    }

    private int normalizeGrade(Integer grade, Integer legacyStage) {
        if (grade != null && grade >= 1 && grade <= 12) return grade;
        return switch (legacyStage == null ? 3 : legacyStage) {
            case 1 -> 1;
            case 2 -> 4;
            case 4 -> 10;
            default -> 7;
        };
    }

    private int stageFromGrade(int grade) {
        if (grade <= 3) return 1;
        if (grade <= 6) return 2;
        if (grade <= 9) return 3;
        return 4;
    }

    private int gradeFromStage(Integer stage) {
        return switch (stage == null ? 3 : stage) {
            case 1 -> 1;
            case 2 -> 4;
            case 4 -> 10;
            default -> 7;
        };
    }

    private int canonicalGrade(int stage) {
        return switch (stage) {
            case 1 -> 1;
            case 2 -> 4;
            case 4 -> 10;
            default -> 7;
        };
    }

    private String normalizeEdition(String textbook) {
        if (textbook == null || textbook.isBlank()) return "人教版教材";
        if (textbook.contains("浙教版")) return "浙教版教材";
        if (textbook.contains("苏科版") || textbook.contains("苏教版")) return "苏科版教材";
        return TEXTBOOK_EDITIONS.contains(textbook) ? textbook : "人教版教材";
    }
}
