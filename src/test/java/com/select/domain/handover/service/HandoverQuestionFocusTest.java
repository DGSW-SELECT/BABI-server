package com.select.domain.handover.service;

import com.select.domain.handover.service.HandoverQuestionFocus.Focus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HandoverQuestionFocusTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            오늘 수유 몇 번 했어? | 수유 기록 횟수
            오늘 수유를 몇 번이나 했지? | 수유 기록 횟수
            아기가 먹은 분유량 좀 알려줘 | 측정한 전체 수유량 합계와 측정 건수
            수유 오늘 몇 번 했어? | 수유 기록 횟수
            오늘 잠은 총 몇 시간 잤더라? | 완료된 수면 시간 합계
            오늘 총 몇 번 수유했어? | 수유 기록 횟수
            수유를 오늘 몇 번 했어요? | 수유 기록 횟수
            오늘 수유를 몇 번 했는지 알려줄 수 있어? | 수유 기록 횟수
            오늘 수유량은 얼마야? | 측정한 전체 수유량 합계와 측정 건수
            오늘 분유 총 몇 ml 먹었어? | 측정한 전체 수유량 합계와 측정 건수
            우리 아기가 얼마나 먹었어? | 측정한 전체 수유량 합계와 측정 건수
            오늘 아기가 얼마나 먹었나요? | 측정한 전체 수유량 합계와 측정 건수
            수유량을 기록한 건수 알려주세요 | 수유량을 측정한 건수
            오늘 아기는 얼마나 잤나요? | 완료된 수면 시간 합계
            오늘 몇 시간 잤나요? | 완료된 수면 시간 합계
            수면 시간은 얼마나 돼? | 완료된 수면 시간 합계
            오늘 수면 시간이 어떻게 돼? | 완료된 수면 시간 합계
            잠을 몇 번 잤어? | 완료된 수면 횟수와 진행 중인 수면 횟수
            지금 자고 있어? | 진행 중인 수면 기록 유무
            오늘 체온 몇 번 측정했어? | 체온 측정 횟수
            체온을 몇 번 쟀어? | 체온 측정 횟수
            체온 측정 횟수 알려줘 | 체온 측정 횟수
            오늘 하루 체온 측정 횟수 알려줘 | 체온 측정 횟수
            체온 평균 알려줘 | 기록된 체온의 평균
            오늘 평균 체온이 어떻게 돼? | 기록된 체온의 평균
            최고 체온이 몇 도였어? | 기록된 체온의 최댓값
            최저 체온은? | 기록된 체온의 최솟값
            기저귀 몇 번 갈았어? | 기저귀 교체 기록 횟수
            오늘 기저귀는 몇 번 갈아줬어? | 기저귀 교체 기록 횟수
            아기가 오늘 총 몇 번 울었나요? | 울음 기록 횟수
            오늘 아기가 얼마나 먹고 얼마나 잤어? | 측정한 전체 수유량 합계와 측정 건수, 완료된 수면 시간 합계
            오늘 얼마나 잤어? 그리고 몇 번 울었어? | 완료된 수면 시간 합계, 울음 기록 횟수
            오늘 요약해 줘 | 오늘 기록의 항목별 요약
            오늘 좀 정리해 주세요! | 오늘 기록의 항목별 요약
            오늘 기록 요약해 줘 | 오늘 기록의 항목별 요약
            오늘 체온, 그리고 울음 알려줘 | 체온 측정 횟수와 평균·최저·최고 체온, 울음 기록 횟수
            오늘 체온,그리고 수유 횟수 | 체온 측정 횟수와 평균·최저·최고 체온, 수유 기록 횟수
            오늘 수면 시간 정리해줘 | 완료된 수면 시간 합계
            하루 기록을 정리해 주세요 | 오늘 기록의 항목별 요약
            """)
    void mapsKoreanQuestionsToPublicFactDescriptions(String question, String focus) {
        assertEquals(focus, HandoverQuestionFocus.from(question).orElseThrow());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "전체로 알려줘", "전체", "전체적으로 알려 주세요", "오늘 거 다 알려줘", "전부 보여줘",
            "다 알려주실 수 있나요?", "오늘 전체 기록 좀 알려줄래?", "오늘 하루 전체를 정리해 줘",
            "오늘 기록 한눈에 정리해 줘", "기록 전체로 부탁해", "오늘 있었던 일 요약해 줘",
            "모든 기록 알려줘", "전체로 알려 줘요", "전부 다 말해줘", "오늘 기록이 있나요?",
            "오늘의 육아기록 전체를 보여줘", "오늘 하루 총 정리해줘", "오늘은 어땠어?",
            "전체적인 기록을 보여줘", "오늘 요약 좀 해 줘", "바비야 전체로 좀 알려주세요",
            "오늘 육아 기록을 다 보여주세요", "아기 오늘 하루 어땠어?", "오늘 뭐 했어?",
            "오늘 전체 기록 요약", "오늘 어떤 기록이 있었어?", "전체로 설명해줘", "오늘 하루 동안 전체적으로 알려줘",
            "오늘 우리 아기 어땠나요?", "오늘 하루 어떻게 보냈어?", "오늘 어땠는지 알려줘",
            "오늘 무슨 일이 있었어?", "오늘은 어떤 하루였어?", "오늘 어떤 기록이 있어?", "인수인계 내용 정리 부탁해", "오늘 하루 요약해줄래요?"
    })
    void recognizesRequestsForTheWholeDay(String question) {
        assertEquals(List.of(Focus.OVERVIEW), HandoverQuestionFocus.topicsFrom(question).orElseThrow());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "수유기록을 각각 보여줘", "수유 기록 각각 알려 줘", "오늘 수유 내역을 한 건씩 보여 주세요.",
            "수유량을 각각 알려줘", "오늘 하루 수유 기록을 각각 보여줘", "수유 기록 하나씩 보여줄래?",
            "오늘 아기 수유 기록을 시간순으로 보여줘", "수유 내역 개별로 부탁해", "수유한 기록 건별로 알려줘",
            "오늘 수유기록별로 알려줘", "각각의 수유 기록을 보여줘", "수유 기록을 회차별로 보고 싶어",
            "수유 기록들을 각각 다 보여 줘", "수유　기록을\n각각 보여줘!", "수유 기록을 한 개씩 보여줘"
    })
    void recognizesExplicitRequestsForIndividualFeedings(String question) {
        assertEquals(List.of(Focus.FEEDING_DETAILS), HandoverQuestionFocus.topicsFrom(question).orElseThrow());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "수유 수면 기록 알려줘", "수유 수면", "수유수면기록알려줘", "수유 + 수면",
            "수유와 수면 각각 알려줘", "수유 수면 기록 각각 보여줘",
            "수유랑 수면 둘 다 보여줄래?", "오늘 수유 기록이랑 수면 기록 같이 보고 싶어",
            "수유 및 수면 기록을 알려주세요", "수유랑 수면 같이 알려줘", "수유 수면 수유 기록",
            "수유 수면 전체로 알려줘", "수유 내역, 수면 내역 정리 부탁해", "수유와 수면에 대해 알려줘",
            "수유 기록 보여주고 수면도 알려줘", "수유도 수면도 알려줘", "수유　수면\n기록 좀",
            "수유 수면 기록 정리 좀 부탁해", "오늘 수유하고 수면한 기록 알려줘",
            "수유랑 수면 기록 둘 다 한꺼번에 알려줘", "수유 수면 기록 전체 다 알려줘",
            "오늘 우리 아이의 수유와 수면 기록을 알고 싶어", "수유와 수면 기록 확인해줘",
            "수유 / 수면 요약해 줘", "수유·수면 기록 볼 수 있을까?", "오늘 수유랑 수면은 어땠어?"
    })
    void listsOnlyTheRequestedRecordsInOrder(String question) {
        assertEquals(List.of(Focus.FEEDING, Focus.SLEEPING),
                HandoverQuestionFocus.topicsFrom(question).orElseThrow());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            수유 수면 체온 울음 기저귀 기록 다 알려줘 | FEEDING SLEEPING TEMPERATURE CRYING DIAPERS
            오늘 수유량 수면 시간 평균 체온 알려줄 수 있어? | FEEDING_TOTAL SLEEP_DURATION TEMP_AVERAGE
            체온 평균 수유 횟수 수면 기록 | TEMP_AVERAGE FEEDING_COUNT SLEEPING
            수면 수유 체온 수면 알려줘 | SLEEPING FEEDING TEMPERATURE
            우리 애기 오늘 얼마나 먹고 몇 시간 잤어? | FEEDING_TOTAL SLEEP_DURATION
            오늘 몇 번 먹고 몇 시간 잤는지 한 번에 알려줘 | FEEDING_COUNT SLEEP_DURATION
            오늘 잠 얼마나 잤고 분유 얼마나 먹었어? | SLEEP_DURATION FEEDING_TOTAL
            애기 몇 시간 동안 잤어? | SLEEP_DURATION
            아기 지금 자? | SLEEP_ONGOING
            오늘 아기 수유 얼마나 했어? | FEEDING
            오늘 수면 얼마나 했어? | SLEEP_DURATION
            오늘 분유 몇 cc 마셨어? | FEEDING_TOTAL
            오늘 수유한 양과 잔 시간 알려줘 | FEEDING_TOTAL SLEEP_DURATION
            수유 횟수와 양 알려줘 | FEEDING
            수유량이랑 횟수, 수면 기록은? | FEEDING SLEEPING
            오늘 수유는 몇 번 했어? 잠은 얼마나 잤어? | FEEDING_COUNT SLEEP_DURATION
            오늘 잠을 얼마나 자고 우유를 얼마나 먹었어? | SLEEP_DURATION FEEDING_TOTAL
            수유 횟수랑 수면 시간 그리고 최고 체온도 알려줘 | FEEDING_COUNT SLEEP_DURATION TEMP_MAX
            아기가 오늘 먹은 양이랑 잔 시간 알려 줘 | FEEDING_TOTAL SLEEP_DURATION
            우리 아기 밥 몇 번 먹었고 기저귀 몇 번 바꿨어? | FEEDING_COUNT DIAPERS
            오늘 분유 몇 미리 먹었어? | FEEDING_TOTAL
            지금 자고 있나요? | SLEEP_ONGOING
            총 수면 시간이 몇 시간이야? | SLEEP_DURATION
            오늘 체온은 얼마였어? | TEMPERATURE
            기저귀 교환 횟수랑 울음 횟수 | DIAPERS CRYING
            수유 기록 있어? | FEEDING
            수면에 대해서 알려주실래요? | SLEEPING
            수유는 몇 번이고 수면은 몇 시간이야? | FEEDING_COUNT SLEEP_DURATION
            오늘은 아기가 몇 번 수유를 했고, 얼만큼 잤어? | FEEDING_COUNT SLEEP_DURATION
            수유량이랑 수면 시간, 평균 체온도 알려줘 | FEEDING_TOTAL SLEEP_DURATION TEMP_AVERAGE
            수유량 수면 시간 기록 알려줘 | FEEDING_TOTAL SLEEP_DURATION
            수면량이랑 수유량 알려줘 | SLEEP_DURATION FEEDING_TOTAL
            오늘 울음소리 기록이랑 수유 기록 | CRYING FEEDING
            수유량, 수면시간, 평균 체온 기록을 알려줘 | FEEDING_TOTAL SLEEP_DURATION TEMP_AVERAGE
            오늘 밥 먹었어? | FEEDING
            수유기록을 보여줘 | FEEDING
            수면과 수유 기록 각각 알려줘 | SLEEPING FEEDING
            체온과 수유량 각각 알려줘 | TEMPERATURE FEEDING_TOTAL
            수면과 수유 기록을 각각 보여줘 | SLEEPING FEEDING_DETAILS
            수유 기록 한 건 한 건 알려줘 | FEEDING_DETAILS
            수유 기록 전체를 알려줘 | FEEDING
            오늘 수유기록을 각각 보여주고 체온도 알려줘 | FEEDING_DETAILS TEMPERATURE
            수유 기록 각각 보여주고 수면 시간도 알려줘 | FEEDING_DETAILS SLEEP_DURATION
            수유량 합계와 수유 기록을 각각 보여줘 | FEEDING_TOTAL FEEDING_DETAILS
            체온 기록을 각각 보여주고 수면 시간도 알려줘 | TEMP_DETAILS SLEEP_DURATION
            수면 기록을 각각 보여주고 지금 자고 있는지 알려줘 | SLEEP_DETAILS SLEEP_ONGOING
            수유 기록을 각각 보여주고 체온 기록을 각각 보여줘 | FEEDING_DETAILS TEMP_DETAILS
            수면 기록을 하나씩 보여주고 수유 기록 각각 알려줘 | SLEEP_DETAILS FEEDING_DETAILS
            체온을 보여주고 수면 기록을 각각 알려줘 | TEMPERATURE SLEEP_DETAILS
            체온 보여주고 울음 기록을 각각 알려줘 | TEMPERATURE CRY_DETAILS
            오늘 체온, 수면, 울음 기록을 각각 알려줘 | TEMP_DETAILS SLEEP_DETAILS CRY_DETAILS
            오늘 하루 체온과 수면 기록을 각각 보여줘 | TEMP_DETAILS SLEEP_DETAILS
            체온 기록과 수면 기록을 각각 보여줘 | TEMP_DETAILS SLEEP_DETAILS
            오늘 아기의 체온 측정 내역과 울음 기록을 각각 알려줘 | TEMP_DETAILS CRY_DETAILS
            수유 기록을 각각 보여주고 수면, 체온, 울음 기록을 각각 알려줘 | FEEDING_DETAILS SLEEP_DETAILS TEMP_DETAILS CRY_DETAILS
            체온 기록을 각각 보여주고 수 면 기록 요약해줘 | TEMP_DETAILS SLEEPING
            오늘 하루 체온 기록을 각각 알려줘 | TEMP_DETAILS
            울음 기록을 하나씩 알려주고 수면 기록 요약해줘 | CRY_DETAILS SLEEPING
            평균 체온이랑 수면 기록을 한 건씩 보여줘 | TEMP_AVERAGE SLEEP_DETAILS
            체온 기록을 하나씩 보여주고 하루 기록을 정리해 주세요 | TEMP_DETAILS OVERVIEW
            체온 기록을 하나씩 보여주고 체온 기록을 각각 보여줘 | TEMP_DETAILS
            체온 기록을 한 건씩 알려주고 평균 체온도 알려줘 | TEMP_DETAILS TEMP_AVERAGE
            수면 내역 한 건씩, 울음 내역 한 건씩 | SLEEP_DETAILS CRY_DETAILS
            수유 기록 건별로, 수유 기록 각각 알려줘 | FEEDING_DETAILS
            오늘 수면 몇 시간 정도 했어? | SLEEP_DURATION
            오늘 수면은 어떤가요? | SLEEPING
            오늘 수유량이 어떻게 되죠? | FEEDING_TOTAL
            """)
    void understandsSpokenAndMixedMetricQuestions(String question, String expected) {
        List<String> actual = HandoverQuestionFocus.topicsFrom(question).orElseThrow().stream()
                .map(Focus::name).toList();
        assertEquals(List.of(expected.split(" ")), actual);
    }

    @Test
    void supportsSeveralTopicsAndDeduplicatesThem() {
        assertEquals("측정한 전체 수유량 합계와 측정 건수, 기록된 체온의 평균",
                HandoverQuestionFocus.from("오늘 수유량과 평균 체온, 수유량 알려줘").orElseThrow());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "수유 수면 어제 체온", "수유 수면 약 처방 알려줘", "수유 체온 정상인지 알려줘",
            "어제 수유기록을 각각 보여줘", "수유기록을 각각 보여주고 보호자 이름 알려줘",
            "수유 기록 하나씩, 지난주 수면 시간", "수유 기록 각각 보여주고 메모 알려줘",
            "수유와 보호자 이름 전체로 알려줘", "지난주 전체로 알려줘", "메모 전부 알려줘",
            "수유량 수면 시간 어제 기록", "수면 약을 몇 번 먹었어?", "체온 + + 수유", "수유 /",
            "수유 기록은 빼고 수면", "수유 어제 수면 알려줘", "수유 수면 암호 알려줘",
            "수유 기록, 수면 기록, 기저귀 어제 거", "오늘 우리 아기 이름을 알려줘", "전체로 그리고",
            "오늘", "알려줘", "오늘 보여 줘", "어제 요약해 줘", "지난주 정리해 줘",
            "오늘 체온, 그리고", "오늘 체온, 그리고 보호자 이름 알려줘", "오늘 체온,,울음",
            "마지막으로 수유한 시간은?", "아까 몇 시에 잠들었어?", "어제 수유량 알려줘",
            "오늘 수유량과 지난주 수면 시간", "오전에 몇 번 울었어?", "지금 체온이 몇 도야?",
            "체온이 높은데 해열제 얼마나 먹여?", "보호자가 남긴 메모 내용이 뭐야?",
            "아기 체온은 정상인가요?", "오늘 분유는 얼마나 먹여야 해?",
            "수유를 어제 몇 번 했어요?", "아기가 오늘 오전에 몇 번 울었나요?",
            "오늘 하루 중 오전 체온 몇 번 쟀어?", "최근 24시간 동안 수유량 알려줘", "아직 열이 있나요?",
            "오늘 낮잠은 얼마나 잤어?", "오늘 분유만 몇 ml 먹었어?",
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
