package com.edu.k12tutor.service;

import com.edu.k12tutor.common.BizException;
import com.edu.k12tutor.dto.StudyDTOs.DailyItem;
import com.edu.k12tutor.dto.StudyDTOs.ModuleItem;
import com.edu.k12tutor.dto.StudyDTOs.QuizStats;
import com.edu.k12tutor.dto.StudyDTOs.StudySummaryDTO;
import com.edu.k12tutor.entity.StudyRecord;
import com.edu.k12tutor.entity.User;
import com.edu.k12tutor.mapper.QuizMapper;
import com.edu.k12tutor.mapper.StudyRecordMapper;
import com.edu.k12tutor.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * ============================================================
 * 学习记录与统计服务
 * ------------------------------------------------------------
 * 职责:
 *   1. record: 各模块学习时长上报, 落 study_record 表
 *   2. summary: 汇总总时长/今日时长/近90日趋势/模块分布/
 *      答题统计(总题量与正确率)/积分等级, 供前端统计图表
 * ============================================================
 */
@Service
@RequiredArgsConstructor
public class StudyService {

    private final StudyRecordMapper studyRecordMapper;
    private final QuizMapper quizMapper;
    private final UserMapper userMapper;

    /**
     * 上报学习时长
     */
    public boolean record(Long userId, String module, String subject, Integer seconds) {
        if (module == null || module.isBlank()) {
            throw new BizException("模块名不能为空");
        }
        if (seconds == null || seconds <= 0) {
            throw new BizException("学习秒数必须大于0");
        }
        StudyRecord rec = new StudyRecord();
        rec.setUserId(userId);
        rec.setModule(module);
        rec.setSubject(subject == null || subject.isBlank() ? null : subject);
        User currentUser = userMapper.selectById(userId);
        rec.setTextbook(subject == null || subject.isBlank() ? null
                : CurriculumScope.fromRegistration(currentUser == null ? null : currentUser.getTextbook(),
                currentUser == null ? null : currentUser.getGrade(), subject));
        rec.setSeconds(seconds);
        rec.setStudyDate(LocalDate.now());
        return studyRecordMapper.insert(rec) > 0;
    }

    /**
     * 学习统计汇总
     */
    public StudySummaryDTO summary(Long userId) {
        return summary(userId, null);
    }

    public StudySummaryDTO summary(Long userId, String subject) {
        boolean subjectScoped = subject != null && !subject.isBlank();
        User scopedUser = userMapper.selectById(userId);
        String scopedTextbook = subjectScoped
                ? CurriculumScope.fromRegistration(scopedUser == null ? null : scopedUser.getTextbook(),
                scopedUser == null ? null : scopedUser.getGrade(), subject)
                : null;
        StudySummaryDTO dto = new StudySummaryDTO();
        dto.setTotalSeconds(subjectScoped
                ? studyRecordMapper.sumTotalSecondsByScope(userId, subject, scopedTextbook)
                : studyRecordMapper.sumTotalSeconds(userId));
        dto.setTodaySeconds(subjectScoped
                ? studyRecordMapper.sumTodaySecondsByScope(userId, subject, scopedTextbook)
                : studyRecordMapper.sumTodaySeconds(userId));

        // 近90日每日时长
        List<DailyItem> daily = new ArrayList<>();
        List<Map<String, Object>> dailyRows = subjectScoped
                ? studyRecordMapper.sumDailyByScope(userId, subject, scopedTextbook)
                : studyRecordMapper.sumDaily(userId);
        for (Map<String, Object> row : dailyRows) {
            daily.add(new DailyItem(
                    String.valueOf(row.get("date")),
                    ((Number) row.get("seconds")).longValue()));
        }
        dto.setDaily(daily);

        // 模块分布
        List<ModuleItem> modules = new ArrayList<>();
        List<Map<String, Object>> moduleRows = subjectScoped
                ? studyRecordMapper.sumByModuleByScope(userId, subject, scopedTextbook)
                : studyRecordMapper.sumByModule(userId);
        for (Map<String, Object> row : moduleRows) {
            modules.add(new ModuleItem(
                    String.valueOf(row.get("module")),
                    ((Number) row.get("seconds")).longValue()));
        }
        dto.setModuleStats(modules);

        // 答题统计: 以分值总和口径计算正确率
        int total = subjectScoped ? quizMapper.sumTotalByScope(userId, subject, scopedTextbook) : quizMapper.sumTotal(userId);
        int score = subjectScoped ? quizMapper.sumScoreByScope(userId, subject, scopedTextbook) : quizMapper.sumScore(userId);
        double correctRate = total == 0 ? 0.0 : Math.round(score * 10000.0 / total) / 100.0;
        int records = subjectScoped ? quizMapper.countRecordsByScope(userId, subject, scopedTextbook) : quizMapper.countRecords(userId);
        dto.setQuizStats(new QuizStats(records, correctRate));

        // 积分与等级
        User user = userMapper.selectById(userId);
        dto.setPoints(user == null ? 0 : user.getPoints());
        dto.setLevel(user == null ? 1 : user.getLevel());
        return dto;
    }
}
