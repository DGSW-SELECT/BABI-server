package com.select.domain.voice.service;

import com.select.domain.baby.entity.Baby;
import com.select.domain.baby.entity.BabyMember;
import com.select.domain.baby.entity.BabyRole;
import com.select.domain.baby.repository.BabyMemberRepository;
import com.select.domain.baby.repository.BabyRepository;
import com.select.domain.care.entity.CareRecordType;
import com.select.domain.care.repository.CareRecordRepository;
import com.select.domain.user.entity.User;
import com.select.domain.user.repository.UserRepository;
import com.select.domain.voice.dto.request.ParsedVoiceRecordRequest;
import com.select.domain.voice.dto.response.VoiceRecordSavedResponse;
import com.select.domain.voice.repository.VoiceInputRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class VoiceRecordSaveIntegrationTest {

    @Autowired private VoiceRecordService voiceRecordService;
    @Autowired private VoiceInputRepository voiceInputRepository;
    @Autowired private CareRecordRepository careRecordRepository;
    @Autowired private BabyMemberRepository babyMemberRepository;
    @Autowired private BabyRepository babyRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private JdbcTemplate jdbcTemplate;

    private User user;
    private Baby baby;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("delete from feeding_records");
        jdbcTemplate.update("delete from sleep_records");
        jdbcTemplate.update("delete from temperature_records");
        jdbcTemplate.update("delete from diaper_records");
        jdbcTemplate.update("delete from cry_records");
        jdbcTemplate.update("delete from growth_records");
        jdbcTemplate.update("delete from voice_inputs");
        jdbcTemplate.update("delete from baby_members");
        jdbcTemplate.update("delete from babies");
        jdbcTemplate.update("delete from user_profile_photos");
        jdbcTemplate.update("delete from users");

        user = userRepository.save(User.builder()
                .email("voice-save-test@example.invalid")
                .passwordHash("test-password-hash")
                .nickname("테스트 보호자")
                .build());
        baby = babyRepository.save(Baby.builder()
                .name("테스트 아기")
                .birthDate(LocalDate.of(2026, 1, 1))
                .createdByUserId(user.getId())
                .build());
        babyMemberRepository.save(BabyMember.builder()
                .babyId(baby.getId())
                .userId(user.getId())
                .role(BabyRole.OWNER)
                .build());
    }

    @Test
    void confirmedTranscriptCreatesVoiceInputAndRecordsForEachDetectedCategory() {
        LocalDateTime parsedAt = LocalDateTime.now();
        VoiceRecordSavedResponse response = voiceRecordService.saveParsed(
                user.getId(),
                baby.getId(),
                new ParsedVoiceRecordRequest(
                        "오후 2시에 분유 120ml 먹이고 2시간 낮잠 잤고 체온 36.5도, 배고파서 아기가 3번 울었어요",
                        List.of(),
                        parsedAt
                )
        );

        assertThat(response.ok()).isTrue();
        assertThat(response.voiceInputId()).isNotNull();
        assertThat(voiceInputRepository.findById(response.voiceInputId()))
                .isPresent()
                .get()
                .extracting(input -> input.getTranscript())
                .isEqualTo("오후 2시에 분유 120ml 먹이고 2시간 낮잠 잤고 체온 36.5도, 배고파서 아기가 3번 울었어요");
        assertThat(response.careRecords())
                .extracting(record -> record.recordType())
                .containsExactlyInAnyOrder(
                        CareRecordType.FEEDING, CareRecordType.SLEEP,
                        CareRecordType.TEMPERATURE, CareRecordType.CRY
                );
        assertThat(response.careRecords())
                .filteredOn(record -> record.recordType() == CareRecordType.FEEDING)
                .singleElement()
                .satisfies(record -> {
                    assertThat(record.amountMl()).isEqualTo(120);
                    assertThat(record.note()).isEqualTo("오후 2시에 분유 120ml 먹이고");
                });
        assertThat(response.careRecords())
                .filteredOn(record -> record.recordType() == CareRecordType.TEMPERATURE)
                .singleElement()
                .satisfies(record -> {
                    assertThat(record.temperatureCelsius()).isEqualByComparingTo("36.5");
                    assertThat(record.note()).isEqualTo("체온 36.5도");
                });
        assertThat(response.careRecords())
                .filteredOn(record -> record.recordType() == CareRecordType.SLEEP)
                .singleElement()
                .satisfies(record -> {
                    assertThat(record.sleepEndAt())
                            .isEqualTo(LocalDateTime.of(parsedAt.toLocalDate(), java.time.LocalTime.of(16, 0)));
                    assertThat(record.note()).isEqualTo("2시간 낮잠 잤고");
                });
        assertThat(response.careRecords())
                .filteredOn(record -> record.recordType() == CareRecordType.CRY)
                .singleElement()
                .satisfies(record -> {
                    assertThat(record.cryType()).isEqualTo("HUNGER");
                    assertThat(record.voiceInputId()).isNull();
                    assertThat(record.note()).isEqualTo("배고파서 아기가 3번 울었어요");
                });
        assertThat(careRecordRepository.findDay(
                baby.getId(), parsedAt.toLocalDate(), null, null, 10, 0
        )).extracting(record -> record.recordType())
                .containsExactlyInAnyOrder(
                        CareRecordType.FEEDING, CareRecordType.SLEEP,
                        CareRecordType.TEMPERATURE, CareRecordType.CRY
                );
    }

    @Test
    void confirmedTemperatureAndCryTranscriptStoresOnlyMatchingMemoInEachCategory() {
        LocalDateTime parsedAt = LocalDateTime.now();
        String transcript = "오후 2시에 아기 체온을 쟀는데 36.5도였어요. "
                + "배고파서 3번 울었고 16분 동안 달랬어요.";

        VoiceRecordSavedResponse response = voiceRecordService.saveParsed(
                user.getId(),
                baby.getId(),
                new ParsedVoiceRecordRequest(transcript, List.of(), parsedAt)
        );

        assertThat(response.ok()).isTrue();
        assertThat(voiceInputRepository.findById(response.voiceInputId()))
                .isPresent()
                .get()
                .extracting(input -> input.getTranscript())
                .isEqualTo(transcript);
        assertThat(response.careRecords())
                .extracting(record -> record.recordType())
                .containsExactlyInAnyOrder(CareRecordType.TEMPERATURE, CareRecordType.CRY);
        assertThat(response.careRecords())
                .filteredOn(record -> record.recordType() == CareRecordType.TEMPERATURE)
                .singleElement()
                .satisfies(record -> {
                    assertThat(record.temperatureCelsius()).isEqualByComparingTo("36.5");
                    assertThat(record.note())
                            .isEqualTo("오후 2시에 아기 체온을 쟀는데 36.5도였어요");
                });
        assertThat(response.careRecords())
                .filteredOn(record -> record.recordType() == CareRecordType.CRY)
                .singleElement()
                .satisfies(record -> {
                    assertThat(record.cryType()).isEqualTo("HUNGER");
                    assertThat(record.note()).isEqualTo("배고파서 3번 울었고 16분 동안 달랬어요");
                });

        var listedRecords = careRecordRepository.findDay(
                baby.getId(), parsedAt.toLocalDate(), null, null, 10, 0
        );
        assertThat(listedRecords)
                .extracting(record -> record.recordType())
                .containsExactlyInAnyOrder(CareRecordType.TEMPERATURE, CareRecordType.CRY);
        assertThat(listedRecords)
                .extracting(record -> record.note())
                .containsExactlyInAnyOrder(
                        "오후 2시에 아기 체온을 쟀는데 36.5도였어요",
                        "배고파서 3번 울었고 16분 동안 달랬어요"
                );
    }

    @Test
    void confirmedFeedingAndSleepTranscriptStoresSplitMemos() {
        LocalDateTime parsedAt = LocalDateTime.of(2026, 12, 4, 15, 0);
        String transcript = "오전 8시에 분유 120ml 먹였어요. 30분 동안 낮잠 잤어요.";

        VoiceRecordSavedResponse response = voiceRecordService.saveParsed(
                user.getId(),
                baby.getId(),
                new ParsedVoiceRecordRequest(transcript, List.of(), parsedAt)
        );

        assertThat(response.careRecords())
                .extracting(record -> record.recordType())
                .containsExactlyInAnyOrder(CareRecordType.FEEDING, CareRecordType.SLEEP);
        assertThat(response.careRecords())
                .filteredOn(record -> record.recordType() == CareRecordType.FEEDING)
                .singleElement()
                .satisfies(record -> {
                    assertThat(record.amountMl()).isEqualTo(120);
                    assertThat(record.occurredAt()).isEqualTo(LocalDateTime.of(2026, 12, 4, 8, 0));
                    assertThat(record.note()).isEqualTo("오전 8시에 분유 120ml 먹였어요");
                });
        assertThat(response.careRecords())
                .filteredOn(record -> record.recordType() == CareRecordType.SLEEP)
                .singleElement()
                .satisfies(record -> {
                    assertThat(record.sleepEndAt()).isEqualTo(LocalDateTime.of(2026, 12, 4, 8, 30));
                    assertThat(record.note()).isEqualTo("30분 동안 낮잠 잤어요");
                });
    }
}
