package com.edu.k12tutor.service;

import com.edu.k12tutor.common.BizException;
import com.edu.k12tutor.dto.PointsRankingDTOs.RankingResp;
import com.edu.k12tutor.dto.PointsRankingDTOs.UserRow;
import com.edu.k12tutor.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/** 积分排名规则服务，供初中首页排名弹框使用。 */
@Service
@RequiredArgsConstructor
public class PointsRankingService {

    private final UserMapper userMapper;

    public RankingResp getRanking(Long userId, String keyword) {
        if (userId == null) throw new BizException("用户不能为空");
        List<UserRow> all = userMapper.selectPointsRanking();
        UserRow current = all.stream()
                .filter(row -> userId.equals(row.getUserId()))
                .findFirst()
                .orElseThrow(() -> new BizException("用户不存在"));
        List<UserRow> searchResults = keyword == null || keyword.isBlank()
                ? List.of()
                : userMapper.searchPointsUsers(keyword.trim());
        // 返回完整排序供“添加用户后仅展示指定对象”使用，9人窗口由前端按当前标签动态计算。
        return new RankingResp(current, all, searchResults);
    }
}
