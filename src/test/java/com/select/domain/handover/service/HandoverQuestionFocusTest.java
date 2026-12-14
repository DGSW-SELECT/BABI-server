package com.select.domain.handover.service;

import com.select.domain.care.entity.FeedingType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HandoverQuestionFocusTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            오늘 수유 몇 번 했어? | 수유 기록 횟수
            오늘 수유를 몇 번이나 했지? | 수유 기록 횟수
            아기가 먹은 분유량 좀 알려줘 | 측정한 분유량 합계와 측정 건수
            수유 오늘 몇 번 했어? | 수유 기록 횟수
            오늘 잠은 총 몇 시간 잤더라? | 완료된 수면 시간 합계
            오늘 총 몇 번 수유했어? | 수유 기록 횟수
            수유를 오늘 몇 번 했어요? | 수유 기록 횟수
            오늘 수유를 몇 번 했는지 알려줄 수 있어? | 수유 기록 횟수
            오늘 수유량은 얼마야? | 측정한 전체 수유량 합계와 측정 건수
            오늘 하루 수유량 알려줘 | 측정한 전체 수유량 합계와 측정 건수
            오늘 분유 총 몇 ml 먹었어? | 측정한 분유량 합계와 측정 건수
            오늘 분유만 몇 ml 먹었어? | 측정한 분유량 합계와 측정 건수
            오늘 분유 수유 몇 번 했어? | 분유 기록 횟수
            모유를 얼마나 먹었어? | 측정한 모유량 합계와 측정 건수
            모유 수유 몇 번 했어? | 모유 기록 횟수
            오늘 몇 번 모유 수유했어? | 모유 기록 횟수
            오늘 모유량을 기록한 횟수 | 모유량을 측정한 건수
            오늘 분유량을 측정한 건수 | 분유량을 측정한 건수
            우리 아기가 얼마나 먹었어? | 측정한 전체 수유량 합계와 측정 건수
            오늘 아기가 얼마나 먹었나요? | 측정한 전체 수유량 합계와 측정 건수
            수유량을 기록한 건수 알려주세요 | 수유량을 측정한 건수
            오늘 아기는 얼마나 잤나요? | 완료된 수면 시간 합계
            오늘 몇 시간 잤나요? | 완료된 수면 시간 합계
            수면 시간은 얼마나 돼? | 완료된 수면 시간 합계
            오늘 수면 시간이 어떻게 돼? | 완료된 수면 시간 합계
            잠을 몇 번 잤어? | 완료된 수면 횟수와 진행 중인 수면 횟수
            지금 자고 있어? | 진행 중인 수면 기록 유무
            아직 자고 있어? | 진행 중인 수면 기록 유무
            아직도 자는 중이야? | 진행 중인 수면 기록 유무
            오늘 하루 동안 몇 시간이나 잤나요? | 완료된 수면 시간 합계
            오늘 체온 몇 번 측정했어? | 체온 측정 횟수
            체온을 몇 번 쟀어? | 체온 측정 횟수
            체온 측정 횟수 알려줘 | 체온 측정 횟수
            체온 평균 알려줘 | 기록된 체온의 평균
            오늘 평균 체온이 어떻게 돼? | 기록된 체온의 평균
            최고 체온이 몇 도였어? | 기록된 체온의 최댓값
            최저 체온은? | 기록된 체온의 최솟값
            기저귀 몇 번 갈았어? | 기저귀 교체 기록 횟수
            오늘 기저귀는 몇 번 갈아줬어? | 기저귀 교체 기록 횟수
            아기가 오늘 총 몇 번 울었나요? | 울음 기록 횟수
            오늘 아기가 얼마나 먹고 얼마나 잤어? | 측정한 전체 수유량 합계와 측정 건수, 완료된 수면 시간 합계
            오늘 얼마나 잤어? 그리고 몇 번 울었어? | 완료된 수면 시간 합계, 울음 기록 횟수
            하루 기록을 정리해 주세요 | 오늘 기록의 항목별 요약
            """)
    void mapsKoreanQuestionsToPublicFactDescriptions(String question, String focus) {
        assertEquals(focus, HandoverQuestionFocus.from(question).orElseThrow());
    }

    @Test
    void supportsSeveralTopicsAndDeduplicatesThem() {
        assertEquals("측정한 전체 수유량 합계와 측정 건수, 기록된 체온의 평균",
                HandoverQuestionFocus.from("오늘 수유량과 평균 체온, 수유량 알려줘").orElseThrow());
    }

    @Test
    void distinguishesMilkTypesAndKeepsTheOverviewAndTotalSeparate() {
        var topics = HandoverQuestionFocus.topicsFrom("하루 기록, 분유량, 모유 횟수, 수유량, 분유량 알려줘").orElseThrow();

        assertEquals(4, topics.size());
        assertNull(topics.get(0).feedingType());
        assertEquals(FeedingType.FORMULA, topics.get(1).feedingType());
        assertEquals(FeedingType.BREAST_MILK, topics.get(2).feedingType());
        assertNull(topics.get(3).feedingType());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "마지막으로 수유한 시간은?", "아까 몇 시에 잠들었어?", "어제 수유량 알려줘",
            "오늘 수유량과 지난주 수면 시간", "오전에 몇 번 울었어?", "지금 체온이 몇 도야?",
            "체온이 높은데 해열제 얼마나 먹여?", "보호자가 남긴 메모 내용이 뭐야?",
            "아기 체온은 정상인가요?", "오늘 분유는 얼마나 먹여야 해?",
            "수유를 어제 몇 번 했어요?", "아기가 오늘 오전에 몇 번 울었나요?",
            "오늘 낮잠은 얼마나 잤어?", "어제 분유만 몇 ml 먹었어?", "지난 하루 모유량 알려줘",
            "오늘 하루 중 오전 체온 몇 번 쟀어?", "오늘 분유량과 어제 모유량 알려줘",
            "최근 24시간 동안 수유량 알려줘", "지금 모유 얼마나 먹여야 해?", "아직 열이 있나요?",
            "오늘 아기가 얼마나 먹었고 기저귀는 누가 갈았어?",
            "오늘 수유에 어울리는 음악 추천해줘", "전화번호 010-0000-0000, 수유량 알려줘",
            "보호자 홍길동에게 오늘 수유량 보내줘", "아기 이름이 뭐야?", "약을 몇 번 먹었어?", "오늘 수유량과", "　 "
    })
    void rejectsUnrelatedPrivateOrUnavailableDetailsIncludingMixedQuestions(String question) {
        assertTrue(HandoverQuestionFocus.from(question).isEmpty());
    }

    @Test
    void rejectsMissingAndOversizedInput() {
        assertTrue(HandoverQuestionFocus.from(null).isEmpty());
        assertTrue(HandoverQuestionFocus.from(" ".repeat(301) + "수유량").isEmpty());
    }
}
