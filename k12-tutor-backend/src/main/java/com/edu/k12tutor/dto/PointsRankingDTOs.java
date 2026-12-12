package com.edu.k12tutor.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** 初中首页积分排名接口 DTO。 */
public class PointsRankingDTOs {

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UserRow {
        private Long userId;
        private String username;
        private String nickname;
        private Integer points;
        private Integer rank;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RankingResp {
        private UserRow currentUser;
        private List<UserRow> ranking;
        private List<UserRow> searchResults;
    }
}
