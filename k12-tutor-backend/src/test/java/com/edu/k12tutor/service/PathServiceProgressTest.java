package com.edu.k12tutor.service;

import com.edu.k12tutor.agent.LearningPathAgentClient;
import com.edu.k12tutor.common.BizException;
import com.edu.k12tutor.entity.JuniorSubjectState;
import com.edu.k12tutor.entity.LearningPath;
import com.edu.k12tutor.entity.PathNode;
import com.edu.k12tutor.mapper.JuniorStateMapper;
import com.edu.k12tutor.mapper.KnowledgeMapper;
import com.edu.k12tutor.mapper.PathMapper;
import com.edu.k12tutor.mapper.UserMapper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PathServiceProgressTest {

    @Test
    void rejectsLaterNodeWhenPreviousLearningOrPracticeIsIncomplete() {
        Fixture fixture = fixture("""
                {
                  "n1-learning":true,
                  "n2-learning":true,
                  "n2-practice":true
                }
                """);

        BizException error = assertThrows(BizException.class,
                () -> fixture.service.updateProgress(7L, 22L, "done"));

        assertEquals("前序节点的学习资源和练习尚未全部完成", error.getMessage());
    }

    @Test
    void acceptsNodeOnlyAfterPreviousAndCurrentRequirementsAreComplete() {
        Fixture fixture = fixture("""
                {
                  "n1-learning":true,
                  "n1-practice":true,
                  "n2-learning":true,
                  "n2-practice":true
                }
                """);
        when(fixture.pathMapper.countPreviousUndone(100L, 2)).thenReturn(0);
        when(fixture.pathMapper.updateNodeStatus(22L, "done")).thenReturn(1);

        assertTrue(fixture.service.updateProgress(7L, 22L, "done"));

        verify(fixture.pathMapper).updateNodeStatus(22L, "done");
    }

    private Fixture fixture(String progressJson) {
        PathMapper pathMapper = mock(PathMapper.class);
        JuniorStateMapper stateMapper = mock(JuniorStateMapper.class);
        PathService service = new PathService(pathMapper, mock(KnowledgeMapper.class),
                mock(LearningPathAgentClient.class), mock(UserMapper.class), stateMapper);

        PathNode first = node(11L, 1);
        PathNode second = node(22L, 2);
        LearningPath path = new LearningPath();
        path.setId(100L);
        path.setUserId(7L);
        path.setSubject("人工智能通识");
        path.setStage(3);
        path.setTextbook("浙教版人工智能通识七年级上册");
        JuniorSubjectState state = new JuniorSubjectState();
        state.setPathId(100L);
        state.setProgressJson(progressJson);
        state.setResourcesJson("""
                [
                  {"resourceKey":"n1-learning","kind":"ppt","pathNodeId":11},
                  {"resourceKey":"n1-practice","kind":"quiz","pathNodeId":11},
                  {"resourceKey":"n2-learning","kind":"video","pathNodeId":22},
                  {"resourceKey":"n2-practice","kind":"quiz","pathNodeId":22}
                ]
                """);

        when(pathMapper.selectNodeById(22L)).thenReturn(second);
        when(pathMapper.selectPathById(100L)).thenReturn(path);
        when(pathMapper.selectNodesByPathId(100L)).thenReturn(List.of(first, second));
        when(stateMapper.select(7L, path.getSubject(), 3, path.getTextbook())).thenReturn(state);
        return new Fixture(service, pathMapper);
    }

    private PathNode node(Long id, int seq) {
        PathNode node = new PathNode();
        node.setId(id);
        node.setPathId(100L);
        node.setSeq(seq);
        node.setStatus(seq == 1 ? "done" : "doing");
        return node;
    }

    private record Fixture(PathService service, PathMapper pathMapper) {}
}
