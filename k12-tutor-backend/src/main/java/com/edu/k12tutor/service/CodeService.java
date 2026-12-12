package com.edu.k12tutor.service;

import com.edu.k12tutor.common.BizException;
import com.edu.k12tutor.dto.CodeDTOs.CodeRunResp;
import com.edu.k12tutor.dto.CodeDTOs.CodeTestCaseReq;
import com.edu.k12tutor.dto.CodeDTOs.CodeTestResultResp;
import com.edu.k12tutor.dto.CodeDTOs.TemplateDTO;
import com.edu.k12tutor.mapper.CodeTemplateMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * ============================================================
 * 在线编程服务
 * ------------------------------------------------------------
 * 职责:
 *   1. run: 用 ProcessBuilder 在服务器本地执行 Python 代码
 *      - 代码写入临时文件执行, 结束后删除
 *      - 超时 10 秒强制杀进程(exitCode=-1)
 *      - Windows 命令为 "python", 加 -X utf8 并以 UTF-8 读取
 *        stdout/stderr, 避免中文输出乱码
 *      - 支持传入 stdin 作为标准输入
 *   2. templates: 按学段/主题查询预置代码模板
 * 安全说明: 演示项目在本机执行, 生产环境应使用沙箱容器隔离。
 * ============================================================
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CodeService {

    /** 代码执行超时(秒) */
    private static final int TIMEOUT_SECONDS = 10;
    private static final int MAX_TEST_CASES = 20;

    private final CodeTemplateMapper codeTemplateMapper;

    /** 执行 Python 代码, 返回 stdout/stderr/exitCode/耗时。 */
    public CodeRunResp run(String language, String code, String stdin) {
        validate(language, code);
        return execute(code, stdin);
    }

    /** 校验代码后按输入分别运行，供编程题自动测试使用。 */
    public List<CodeTestResultResp> runTests(String language, String code, List<CodeTestCaseReq> tests) {
        validate(language, code);
        if (tests == null || tests.isEmpty()) {
            throw new BizException("测试用例不能为空");
        }
        if (tests.size() > MAX_TEST_CASES) {
            throw new BizException("一次最多运行 " + MAX_TEST_CASES + " 个测试用例");
        }
        return tests.stream()
                .map(test -> new CodeTestResultResp(
                        test.getName(),
                        execute(code, test.getStdin())))
                .toList();
    }

    private void validate(String language, String code) {
        if (language == null || !language.equalsIgnoreCase("python")) {
            throw new BizException("目前仅支持 Python 语言");
        }
        if (code == null || code.isBlank()) {
            throw new BizException("代码不能为空");
        }
    }

    private CodeRunResp execute(String code, String stdin) {
        Path tmpFile = null;
        long start = System.currentTimeMillis();
        try {
            tmpFile = Files.createTempFile("k12code_", ".py");
            Files.writeString(tmpFile, code, StandardCharsets.UTF_8);
            ProcessBuilder pb = new ProcessBuilder("python", "-X", "utf8", tmpFile.toAbsolutePath().toString());
            pb.environment().put("PYTHONIOENCODING", "utf-8");
            pb.redirectErrorStream(false);
            Process process = pb.start();
            try (OutputStream os = process.getOutputStream()) {
                if (stdin != null && !stdin.isEmpty()) os.write(stdin.getBytes(StandardCharsets.UTF_8));
            } catch (Exception ignore) { }

            StringBuilder stdout = new StringBuilder();
            StringBuilder stderr = new StringBuilder();
            Thread outReader = streamReader(process.getInputStream(), stdout);
            Thread errReader = streamReader(process.getErrorStream(), stderr);
            outReader.start();
            errReader.start();
            boolean finished = process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            int exitCode;
            if (!finished) {
                process.destroyForcibly();
                exitCode = -1;
                stderr.append("\n[系统提示] 代码执行超过 ").append(TIMEOUT_SECONDS).append(" 秒, 已被强制终止。");
            } else {
                exitCode = process.exitValue();
            }
            outReader.join(1000);
            errReader.join(1000);
            return new CodeRunResp(stdout.toString(), stderr.toString(), exitCode,
                    System.currentTimeMillis() - start);
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            log.error("代码执行失败", e);
            return new CodeRunResp("", "代码执行失败: " + e.getMessage(), -1,
                    System.currentTimeMillis() - start);
        } finally {
            if (tmpFile != null) {
                try { Files.deleteIfExists(tmpFile); } catch (Exception ignore) { }
            }
        }
    }

    /**
     * 构造异步流读取线程(UTF-8 解码)
     */
    private Thread streamReader(java.io.InputStream is, StringBuilder sink) {
        return new Thread(() -> {
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    sink.append(line).append('\n');
                }
            } catch (Exception ignore) {
                // 进程被杀时流会关闭, 忽略
            }
        });
    }

    /**
     * 查询编程模板列表(stage/topic/subject 可选过滤)
     * 数据库字段 descr -> 契约字段 desc
     */
    public List<TemplateDTO> templates(Integer stage, String topic, String subject) {
        return codeTemplateMapper.selectList(stage, topic, subject).stream().map(t -> {
            TemplateDTO dto = new TemplateDTO();
            dto.setTemplateId(t.getId());
            dto.setTitle(t.getTitle());
            dto.setLanguage(t.getLanguage());
            dto.setCode(t.getCode());
            dto.setDesc(t.getDescr());
            return dto;
        }).toList();
    }
}
