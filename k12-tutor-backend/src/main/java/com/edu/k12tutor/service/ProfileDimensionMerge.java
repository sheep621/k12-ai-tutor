package com.edu.k12tutor.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Applies a supplemental profile response without letting blank dimensions erase existing evidence. */
final class ProfileDimensionMerge {
    static final List<String> DIMENSIONS = List.of(
            "知识掌握", "学习投入", "学习兴趣", "纠错反思", "实践应用", "学习习惯");

    private static final Pattern LABEL_PATTERN = Pattern.compile(
            "(知识掌握|学习投入|学习兴趣|纠错反思|实践应用|学习习惯)\\s*[：:]");
    private static final Pattern EMPTY_VALUE = Pattern.compile("^[\\s；;，,。:：、|\\-]*$");

    private ProfileDimensionMerge() {}

    static Set<String> providedDimensions(String input) {
        String text = input == null ? "" : input.replace("[profile-analysis]", "").trim();
        Matcher matcher = LABEL_PATTERN.matcher(text);
        List<LabelPosition> labels = new ArrayList<>();
        while (matcher.find()) labels.add(new LabelPosition(matcher.group(1), matcher.start(), matcher.end()));

        Set<String> provided = new LinkedHashSet<>();
        for (int i = 0; i < labels.size(); i++) {
            LabelPosition current = labels.get(i);
            int end = i + 1 < labels.size() ? labels.get(i + 1).labelStart() : text.length();
            String value = text.substring(current.valueStart(), end);
            if (!EMPTY_VALUE.matcher(value).matches()) provided.add(current.name());
        }
        return provided;
    }

    static String merge(ObjectMapper mapper, String existingJson, String generatedJson,
                        Set<String> providedDimensions) throws Exception {
        if (existingJson == null || existingJson.isBlank()) return generatedJson;
        if (generatedJson == null || generatedJson.isBlank() || providedDimensions.isEmpty()) return existingJson;

        JsonNode existingNode = mapper.readTree(existingJson);
        JsonNode generatedNode = mapper.readTree(generatedJson);
        if (!(existingNode instanceof ObjectNode existing) || !generatedNode.isObject()) return existingJson;

        Map<String, JsonNode> oldByName = dimensionsByName(existingNode.path("dimensions"));
        Map<String, JsonNode> newByName = dimensionsByName(generatedNode.path("dimensions"));
        ArrayNode merged = mapper.createArrayNode();
        for (String name : DIMENSIONS) {
            JsonNode selected = providedDimensions.contains(name) ? newByName.get(name) : oldByName.get(name);
            if (selected == null) selected = oldByName.get(name);
            if (selected == null) selected = newByName.get(name);
            if (selected != null) merged.add(selected.deepCopy());
        }
        existing.set("dimensions", merged);
        return mapper.writeValueAsString(existing);
    }

    private static Map<String, JsonNode> dimensionsByName(JsonNode dimensions) {
        if (!dimensions.isArray()) return Map.of();
        return java.util.stream.StreamSupport.stream(dimensions.spliterator(), false)
                .filter(JsonNode::isObject)
                .filter(node -> !node.path("name").asText("").isBlank())
                .collect(Collectors.toMap(node -> node.path("name").asText(), Function.identity(), (first, ignored) -> first));
    }

    private record LabelPosition(String name, int labelStart, int valueStart) {}
}
