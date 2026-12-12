package com.edu.k12tutor.service;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

/** 生成首页胶片使用的章节卡通图，文字同时包含汉字和拼音。 */
public final class JuniorChapterCardService {
    private JuniorChapterCardService() {}

    public static Map<String, Object> create(String title, String pinyin, String subject) {
        String safeTitle = escape(title);
        String safePinyin = escape(pinyin);
        if (pinyin == null || pinyin.isBlank()) return createSeniorCard(title);
        String svg = "<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 800 420'>" +
                "<rect width='800' height='420' rx='40' fill='#fff6d7'/>" +
                "<circle cx='650' cy='108' r='58' fill='#ffd166'/><circle cx='150' cy='300' r='82' fill='#9be28f'/>" +
                "<path d='M220 285 Q330 150 430 285 L430 350 L220 350Z' fill='#6bc6a7'/>" +
                "<circle cx='325' cy='220' r='64' fill='#ffd9a8'/><circle cx='302' cy='210' r='8'/><circle cx='348' cy='210' r='8'/>" +
                "<path d='M306 245 Q325 260 344 245' stroke='#734b35' stroke-width='6' fill='none'/>" +
                "<text x='400' y='105' text-anchor='middle' font-size='38' font-weight='700' fill='#236b4d'>" + escape(subject) + "学习小故事</text>" +
                "<text x='400' y='185' text-anchor='middle' font-size='48' font-weight='800' fill='#244b3a'>" + safeTitle + "</text>" +
                "<text x='400' y='235' text-anchor='middle' font-size='25' fill='#3b8062'>" + safePinyin + "</text>" +
                "<text x='400' y='315' text-anchor='middle' font-size='26' fill='#6a5131'>跟着小伙伴一起学一学、玩一玩</text></svg>";
        return Map.of("title", title, "pinyin", pinyin, "image", "data:image/svg+xml;base64," + Base64.getEncoder().encodeToString(svg.getBytes(StandardCharsets.UTF_8)));
    }

    private static Map<String, Object> createSeniorCard(String title) {
        String safeTitle = escape(title);
        String svg = "<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 800 420'>" +
                "<rect width='800' height='420' rx='40' fill='#e6f5ff'/>" +
                "<circle cx='650' cy='105' r='58' fill='#ffd166'/><circle cx='150' cy='300' r='82' fill='#9be28f'/>" +
                "<path d='M220 285 Q330 150 430 285 L430 350 L220 350Z' fill='#4da6c8'/>" +
                "<circle cx='325' cy='220' r='64' fill='#ffd9a8'/><circle cx='302' cy='210' r='8'/><circle cx='348' cy='210' r='8'/>" +
                "<path d='M306 245 Q325 260 344 245' stroke='#734b35' stroke-width='6' fill='none'/>" +
                "<text x='400' y='185' text-anchor='middle' font-size='48' font-weight='800' fill='#244b3a'>" + safeTitle + "</text></svg>";
        return Map.of("title", title, "pinyin", "", "image", "data:image/svg+xml;base64," + Base64.getEncoder().encodeToString(svg.getBytes(StandardCharsets.UTF_8)));
    }

    private static String escape(String value) { return String.valueOf(value == null ? "" : value).replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("'", "&apos;"); }
}
