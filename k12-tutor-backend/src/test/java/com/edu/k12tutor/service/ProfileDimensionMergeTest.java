package com.edu.k12tutor.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class ProfileDimensionMergeTest {
    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void detectsOnlyDimensionsWithContent() {
        Set<String> result = ProfileDimensionMerge.providedDimensions(
                "[profile-analysis] 知识掌握：；学习投入：每周学习三小时；学习兴趣： ；纠错反思：会整理错题");

        assertThat(result).containsExactly("学习投入", "纠错反思");
    }

    @Test
    void keepsBlankDimensionScoresAndUpdatesProvidedOnes() throws Exception {
        String existing = profileJson(60, 61, 62, 63, 64, 65, "旧");
        String generated = profileJson(90, 91, 92, 93, 94, 95, "新");

        String merged = ProfileDimensionMerge.merge(
                mapper, existing, generated, Set.of("学习投入", "实践应用"));
        JsonNode dimensions = mapper.readTree(merged).path("dimensions");

        assertThat(score(dimensions, "知识掌握")).isEqualTo(60);
        assertThat(score(dimensions, "学习投入")).isEqualTo(91);
        assertThat(score(dimensions, "学习兴趣")).isEqualTo(62);
        assertThat(score(dimensions, "纠错反思")).isEqualTo(63);
        assertThat(score(dimensions, "实践应用")).isEqualTo(94);
        assertThat(score(dimensions, "学习习惯")).isEqualTo(65);
        assertThat(mapper.readTree(merged).path("summary").asText()).isEqualTo("旧总结");
    }

    private String profileJson(int... scores) throws Exception {
        return profileJson(scores[0], scores[1], scores[2], scores[3], scores[4], scores[5], "");
    }

    private String profileJson(int a, int b, int c, int d, int e, int f, String marker) throws Exception {
        int[] scores = {a, b, c, d, e, f};
        var root = mapper.createObjectNode();
        var dimensions = root.putArray("dimensions");
        for (int i = 0; i < ProfileDimensionMerge.DIMENSIONS.size(); i++) {
            dimensions.addObject()
                    .put("name", ProfileDimensionMerge.DIMENSIONS.get(i))
                    .put("score", scores[i])
                    .put("comment", marker + ProfileDimensionMerge.DIMENSIONS.get(i));
        }
        root.put("summary", marker + "总结");
        root.putArray("interests").add(marker + "兴趣");
        return mapper.writeValueAsString(root);
    }

    private int score(JsonNode dimensions, String name) {
        for (JsonNode dimension : dimensions) {
            if (name.equals(dimension.path("name").asText())) return dimension.path("score").asInt();
        }
        return -1;
    }
}
