package com.edu.k12tutor.service;

import java.util.LinkedHashMap;
import java.util.Map;

/** 低年级章节卡片和降级资源使用的轻量拼音转换。 */
public final class JuniorPinyinService {
    private static final Map<String, String> CHAPTERS = Map.of(
            "拼音王国历险记", "pin yin wang guo li xian ji",
            "10以内加减法乐园", "shi yi nei jia jian fa le yuan",
            "我的第一句英语", "wo de di yi ju ying yu",
            "身边的动植物", "shen bian de dong zhi wu",
            "认识人工智能小伙伴", "ren shi ren gong zhi neng xiao huo ban",
            "我爱我的家", "wo ai wo de jia"
    );
    private static final Map<Character, String> CHARACTERS = createCharacters();

    private JuniorPinyinService() {}

    public static String toPinyin(String text) {
        if (text == null || text.isBlank()) return "xue xi";
        String known = CHAPTERS.get(text.trim());
        if (known != null) return known;
        StringBuilder result = new StringBuilder();
        for (char c : text.toCharArray()) {
            if (Character.isWhitespace(c) || Character.isISOControl(c)) continue;
            String value = CHARACTERS.get(c);
            if (value == null && Character.isLetterOrDigit(c) && c < 128) value = String.valueOf(c).toLowerCase();
            if (value != null) {
                if (!result.isEmpty()) result.append(' ');
                result.append(value);
            }
        }
        return result.isEmpty() ? "xue xi" : result.toString();
    }

    private static Map<Character, String> createCharacters() {
        String chars = "第一二三四五六七八九十拼音王国历险记以内加减法乐园我的句英语身边动植物认识人工智能小伙伴爱家";
        String[] pinyin = {"di","yi","er","san","si","wu","liu","qi","ba","jiu","shi","pin","yin","wang","guo","li","xian","ji","yi","nei","jia","jian","fa","le","yuan","wo","de","ju","ying","yu","shen","bian","dong","zhi","wu","ren","shi","ren","gong","zhi","neng","xiao","huo","ban","ai","jia"};
        Map<Character, String> map = new LinkedHashMap<>();
        for (int i = 0; i < chars.length() && i < pinyin.length; i++) map.put(chars.charAt(i), pinyin[i]);
        return map;
    }
}
