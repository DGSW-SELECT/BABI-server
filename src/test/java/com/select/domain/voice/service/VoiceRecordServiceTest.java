package com.select.domain.voice.service;

import com.select.domain.baby.exception.BabyNotFoundException;
import com.select.domain.baby.repository.BabyRepository;
import com.select.domain.baby.service.AccountContextService;
import com.select.domain.care.analyzer.CareRecordAnalyzer;
import com.select.domain.care.entity.CareRecordType;
import com.select.domain.care.entity.FeedingType;
import com.select.domain.care.service.CareRecordWriter;
import com.select.domain.voice.client.SttClient;
import com.select.domain.voice.client.dto.response.SttResponse;
import com.select.domain.voice.dto.request.ParsedVoiceRecordRequest;
import com.select.domain.voice.dto.request.VoiceRecordRequest;
import com.select.domain.voice.dto.request.VoiceRecordUpdateRequest;
import com.select.domain.voice.dto.response.ParsedVoiceRecordResponse;
import com.select.domain.voice.dto.response.SttTranscriptResponse;
import com.select.domain.voice.dto.response.VoiceInputResponse;
import com.select.domain.voice.entity.SttStatus;
import com.select.domain.voice.entity.VoiceInput;
import com.select.domain.voice.exception.AudioTooLargeException;
import com.select.domain.voice.exception.InvalidAudioException;
import com.select.domain.voice.exception.SttFailedException;
import com.select.domain.voice.exception.SttRequestRateLimitException;
import com.select.domain.voice.exception.VoiceInputNotFoundException;
import com.select.domain.voice.repository.VoiceInputRepository;
import com.select.domain.voice.support.AudioFileSupport;
import com.select.global.exception.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VoiceRecordServiceTest {

    private static final Long BABY_ID = 1L;
    private static final Long USER_ID = 42L;
    private static final Long MEMBER_ID = 7L;

    @Mock
    private VoiceInputRepository voiceInputRepository;

    @Mock
    private CareRecordWriter careRecordWriter;

    @Mock
    private CareRecordAnalyzer careRecordAnalyzer;

    @Mock
    private SttClient sttClient;

    @Mock
    private SttRequestRateLimiter sttRequestRateLimiter;

    @Mock
    private BabyRepository babyRepository;

    @Mock
    private AccountContextService accountContextService;

    @Mock
    private PlatformTransactionManager transactionManager;

    @InjectMocks
    private VoiceRecordService voiceRecordService;

    @BeforeEach
    void setUp() {
        lenient().when(transactionManager.getTransaction(any(TransactionDefinition.class)))
                .thenReturn(new SimpleTransactionStatus());
        lenient().when(accountContextService.resolveForRead(USER_ID, BABY_ID))
                .thenReturn(context(BABY_ID));
        lenient().when(accountContextService.resolveForWrite(USER_ID, BABY_ID))
                .thenReturn(context(BABY_ID));
        lenient().when(babyRepository.findByIdForUpdate(BABY_ID))
                .thenReturn(Optional.of(com.select.domain.baby.entity.Baby.builder()
                        .name("아기")
                        .birthDate(java.time.LocalDate.of(2025, 1, 15))
                        .createdByUserId(USER_ID)
                        .build()));
    }

    @Test
    void transcribeReturnsTrimmedTranscriptWithoutSaving() {
        MultipartFile audio = new MockMultipartFile(
                "audio", "voice.mp3", "audio/mpeg", "audio".getBytes(StandardCharsets.UTF_8)
        );
        when(sttClient.transcribe(audio)).thenReturn(new SttResponse("  분유 먹였어  "));

        SttTranscriptResponse response = voiceRecordService.transcribe(BABY_ID, USER_ID, audio);

        assertThat(response.transcript()).isEqualTo("분유 먹였어");
        verify(accountContextService).resolveForWrite(USER_ID, BABY_ID);
        verify(sttRequestRateLimiter).consume(USER_ID);
        verify(sttClient).transcribe(audio);
        verifyNoInteractions(voiceInputRepository);
    }

    @Test
    void transcribeRejectsEmptyAudio() {
        MultipartFile audio = new MockMultipartFile(
                "audio", "voice.mp3", "audio/mpeg", new byte[0]
        );

        assertThatThrownBy(() -> voiceRecordService.transcribe(BABY_ID, USER_ID, audio))
                .isInstanceOf(InvalidAudioException.class);

        verifyNoInteractions(sttClient, voiceInputRepository);
    }

    @Test
    void transcribeRejectsUnsupportedAudioFormat() {
        MultipartFile audio = new MockMultipartFile(
                "audio", "voice.txt", "text/plain", "not-audio".getBytes(StandardCharsets.UTF_8)
        );

        assertThatThrownBy(() -> voiceRecordService.transcribe(BABY_ID, USER_ID, audio))
                .isInstanceOf(InvalidAudioException.class);

        verifyNoInteractions(sttClient, voiceInputRepository);
    }

    @Test
    void transcribeRejectsAudioLargerThanLimit() {
        MultipartFile audio = mock(MultipartFile.class);
        when(audio.isEmpty()).thenReturn(false);
        when(audio.getSize()).thenReturn(AudioFileSupport.MAX_SIZE_BYTES + 1);

        assertThatThrownBy(() -> voiceRecordService.transcribe(BABY_ID, USER_ID, audio))
                .isInstanceOf(AudioTooLargeException.class);

        verifyNoInteractions(sttClient, voiceInputRepository);
    }

    @Test
    void transcribeFailsWhenSttReturnsBlankText() {
        MultipartFile audio = new MockMultipartFile(
                "audio", "voice.mp3", "audio/mpeg", "audio".getBytes(StandardCharsets.UTF_8)
        );
        when(sttClient.transcribe(audio)).thenReturn(new SttResponse("   "));

        assertThatThrownBy(() -> voiceRecordService.transcribe(BABY_ID, USER_ID, audio))
                .isInstanceOf(SttFailedException.class);

        verifyNoInteractions(voiceInputRepository);
    }

    @Test
    void transcribeFailsWhenBabyDoesNotExist() {
        MultipartFile audio = new MockMultipartFile(
                "audio", "voice.mp3", "audio/mpeg", "audio".getBytes(StandardCharsets.UTF_8)
        );
        when(accountContextService.resolveForWrite(USER_ID, BABY_ID))
                .thenThrow(new BabyNotFoundException());

        assertThatThrownBy(() -> voiceRecordService.transcribe(BABY_ID, USER_ID, audio))
                .isInstanceOf(BabyNotFoundException.class);

        verifyNoInteractions(sttClient, voiceInputRepository);
    }

    @Test
    void transcribeStopsBeforeProviderWhenDailyLimitIsExceeded() {
        MultipartFile audio = new MockMultipartFile(
                "audio", "voice.mp3", "audio/mpeg", "audio".getBytes(StandardCharsets.UTF_8)
        );
        doThrow(new SttRequestRateLimitException(
                ErrorCode.STT_RATE_LIMIT_EXCEEDED
        )).when(sttRequestRateLimiter).consume(USER_ID);

        assertThatThrownBy(() -> voiceRecordService.transcribe(BABY_ID, USER_ID, audio))
                .isInstanceOf(SttRequestRateLimitException.class);

        verifyNoInteractions(sttClient, voiceInputRepository);
    }

    @Test
    void parseReturnsPreviewWithoutSaving() {
        MultipartFile audio = new MockMultipartFile(
                "audio", "voice.webm", "audio/webm", "audio".getBytes(StandardCharsets.UTF_8)
        );
        String transcript = "분유 120ml 먹이고 체온 36.5도, 아기가 3번 울었어요";
        when(sttClient.transcribe(audio)).thenReturn(new SttResponse(transcript));
        when(careRecordAnalyzer.analyze(any(), any())).thenReturn(List.of(
                new com.select.domain.care.analyzer.CareRecordDraft(
                        CareRecordType.FEEDING,
                        LocalDateTime.of(2026, 11, 16, 10, 0),
                        120,
                        null,
                        FeedingType.FORMULA,
                        null,
                        transcript
                ),
                new com.select.domain.care.analyzer.CareRecordDraft(
                        CareRecordType.TEMPERATURE,
                        LocalDateTime.of(2026, 11, 16, 10, 0),
                        null,
                        null,
                        null,
                        null,
                        transcript,
                        new java.math.BigDecimal("36.5"),
                        null
                ),
                new com.select.domain.care.analyzer.CareRecordDraft(
                        CareRecordType.CRY,
                        LocalDateTime.of(2026, 11, 16, 10, 0),
                        null,
                        null,
                        null,
                        null,
                        transcript,
                        null,
                        "OTHER"
                )
        ));

        ParsedVoiceRecordResponse response = voiceRecordService.parse(USER_ID, BABY_ID, audio);

        assertThat(response.transcript()).isEqualTo(transcript);
        assertThat(response.items()).hasSize(3);
        assertThat(response.items().getFirst().type()).isEqualTo("feeding");
        assertThat(response.items().getFirst().label()).contains("120ml");
        assertThat(response.items()).extracting(item -> item.type())
                .containsExactly("feeding", "temperature", "cry");
        assertThat(response.items().get(1).label()).contains("36.5");
        assertThat(response.items().get(2).label()).contains("울음");
        assertThat(response.parsedAt()).isNotNull();
        verify(accountContextService).resolveForWrite(USER_ID, BABY_ID);
        verify(sttRequestRateLimiter).consume(USER_ID);
        verifyNoInteractions(voiceInputRepository);
    }

    @Test
    void parseUsesCryLabelWhenCryReasonIsUnknown() {
        MultipartFile audio = new MockMultipartFile(
                "audio", "voice.webm", "audio/webm", "audio".getBytes(StandardCharsets.UTF_8)
        );
        when(sttClient.transcribe(audio)).thenReturn(new SttResponse("기타 내용"));
        when(careRecordAnalyzer.analyze(any(), any())).thenReturn(List.of(
                new com.select.domain.care.analyzer.CareRecordDraft(
                        CareRecordType.CRY,
                        LocalDateTime.of(2026, 11, 16, 10, 0),
                        null,
                        null,
                        null,
                        null,
                        null
                )
        ));

        ParsedVoiceRecordResponse response = voiceRecordService.parse(USER_ID, BABY_ID, audio);

        assertThat(response.items()).singleElement()
                .extracting(item -> item.label())
                .isEqualTo("😢 울음");
    }

    @Test
    void saveStoresConfirmedTranscriptInVoiceInputs() {
        LocalDateTime createdAt = LocalDateTime.of(2026, 10, 25, 12, 0);
        VoiceInput saved = VoiceInput.builder()
                .babyId(BABY_ID)
                .familyMemberId(MEMBER_ID)
                .transcript("분유 먹였어")
                .sttStatus(SttStatus.COMPLETED)
                .build();
        ReflectionTestUtils.setField(saved, "id", 10L);
        ReflectionTestUtils.setField(saved, "createdAt", createdAt);
        ReflectionTestUtils.setField(saved, "updatedAt", createdAt);
        when(voiceInputRepository.save(any(VoiceInput.class))).thenReturn(saved);

        VoiceInputResponse response = voiceRecordService.save(
                BABY_ID, USER_ID, new VoiceRecordRequest("  분유 먹였어  ")
        );

        ArgumentCaptor<VoiceInput> captor = ArgumentCaptor.forClass(VoiceInput.class);
        verify(voiceInputRepository).save(captor.capture());
        VoiceInput captured = captor.getValue();

        assertThat(captured.getBabyId()).isEqualTo(BABY_ID);
        assertThat(captured.getFamilyMemberId()).isEqualTo(MEMBER_ID);
        assertThat(captured.getAudioUrl()).isNull();
        assertThat(captured.getTranscript()).isEqualTo("분유 먹였어");
        assertThat(captured.getSttStatus()).isEqualTo(SttStatus.COMPLETED);

        assertThat(response.voiceInputId()).isEqualTo(10L);
        assertThat(response.babyId()).isEqualTo(BABY_ID);
        assertThat(response.familyMemberId()).isEqualTo(MEMBER_ID);
        assertThat(response.transcript()).isEqualTo("분유 먹였어");
        assertThat(response.sttStatus()).isEqualTo(SttStatus.COMPLETED);
        assertThat(response.createdAt()).isEqualTo(createdAt);
        assertThat(response.updatedAt()).isEqualTo(createdAt);
    }

    @Test
    void saveParsedStoresCareRecordsUsingPreviewReferenceTime() {
        LocalDateTime parsedAt = LocalDateTime.now().minusMinutes(1);
        VoiceInput saved = VoiceInput.builder()
                .babyId(BABY_ID)
                .familyMemberId(MEMBER_ID)
                .transcript("분유 120ml 먹였어요")
                .sttStatus(SttStatus.COMPLETED)
                .build();
        ReflectionTestUtils.setField(saved, "id", 10L);
        when(voiceInputRepository.save(any(VoiceInput.class))).thenReturn(saved);
        when(careRecordWriter.analyzeAndSave(
                anyLong(), anyLong(), anyLong(), any(), any(LocalDateTime.class)
        )).thenReturn(List.of());

        voiceRecordService.saveParsed(
                USER_ID,
                BABY_ID,
                new ParsedVoiceRecordRequest("분유 120ml 먹였어요", List.of(), parsedAt)
        );

        verify(careRecordWriter).analyzeAndSave(
                BABY_ID, MEMBER_ID, 10L, "분유 120ml 먹였어요", parsedAt
        );
    }

    @Test
    void saveParsedRejectsReferenceTimeOutside24Hours() {
        assertThatThrownBy(() -> voiceRecordService.saveParsed(
                USER_ID,
                BABY_ID,
                new ParsedVoiceRecordRequest(
                        "분유 먹였어요", List.of(), LocalDateTime.now().minusHours(25)
                )
        )).isInstanceOf(com.select.domain.care.exception.CareRecordException.class);

        verifyNoInteractions(voiceInputRepository);
    }

    @Test
    void saveFailsWhenUserIsNotMember() {
        when(accountContextService.resolveForWrite(USER_ID, BABY_ID))
                .thenThrow(new AccessDeniedException("해당 아기의 구성원이 아닙니다."));

        assertThatThrownBy(() -> voiceRecordService.save(
                BABY_ID, USER_ID, new VoiceRecordRequest("분유 먹였어")
        )).isInstanceOf(AccessDeniedException.class);

        verifyNoInteractions(voiceInputRepository);
    }

    @Test
    void getReturnsSavedVoiceInput() {
        LocalDateTime createdAt = LocalDateTime.of(2026, 10, 25, 12, 0);
        VoiceInput saved = VoiceInput.builder()
                .babyId(BABY_ID)
                .familyMemberId(MEMBER_ID)
                .transcript("분유 먹였어")
                .sttStatus(SttStatus.COMPLETED)
                .build();
        ReflectionTestUtils.setField(saved, "id", 10L);
        ReflectionTestUtils.setField(saved, "createdAt", createdAt);
        ReflectionTestUtils.setField(saved, "updatedAt", createdAt);
        when(voiceInputRepository.findByIdAndBabyId(10L, BABY_ID)).thenReturn(Optional.of(saved));

        VoiceInputResponse response = voiceRecordService.get(BABY_ID, USER_ID, 10L);

        assertThat(response.voiceInputId()).isEqualTo(10L);
        assertThat(response.transcript()).isEqualTo("분유 먹였어");
    }

    @Test
    void getFailsWhenVoiceInputDoesNotExist() {
        when(voiceInputRepository.findByIdAndBabyId(10L, BABY_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> voiceRecordService.get(BABY_ID, USER_ID, 10L))
                .isInstanceOf(VoiceInputNotFoundException.class);
    }

    @Test
    void updateChangesTranscriptAndReturnsUpdatedVoiceInput() {
        LocalDateTime createdAt = LocalDateTime.of(2026, 10, 25, 12, 0);
        LocalDateTime updatedAt = LocalDateTime.of(2026, 10, 26, 9, 30);
        VoiceInput saved = VoiceInput.builder()
                .babyId(BABY_ID)
                .familyMemberId(MEMBER_ID)
                .transcript("분유 먹였어")
                .sttStatus(SttStatus.COMPLETED)
                .build();
        ReflectionTestUtils.setField(saved, "id", 10L);
        ReflectionTestUtils.setField(saved, "createdAt", createdAt);
        ReflectionTestUtils.setField(saved, "updatedAt", createdAt);
        when(voiceInputRepository.findByIdAndBabyId(10L, BABY_ID)).thenReturn(Optional.of(saved));
        when(voiceInputRepository.saveAndFlush(saved)).thenAnswer(invocation -> {
            ReflectionTestUtils.setField(saved, "updatedAt", updatedAt);
            return saved;
        });

        VoiceInputResponse response = voiceRecordService.update(
                BABY_ID,
                USER_ID,
                10L,
                new VoiceRecordUpdateRequest("  수정된 분유 기록  ")
        );

        assertThat(saved.getTranscript()).isEqualTo("수정된 분유 기록");
        assertThat(response.voiceInputId()).isEqualTo(10L);
        assertThat(response.transcript()).isEqualTo("수정된 분유 기록");
        assertThat(response.createdAt()).isEqualTo(createdAt);
        assertThat(response.updatedAt()).isEqualTo(updatedAt);
        verify(voiceInputRepository).saveAndFlush(saved);
    }

    @Test
    void updateFailsWhenVoiceInputDoesNotExist() {
        when(voiceInputRepository.findByIdAndBabyId(10L, BABY_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> voiceRecordService.update(
                BABY_ID,
                USER_ID,
                10L,
                new VoiceRecordUpdateRequest("수정된 분유 기록")
        )).isInstanceOf(VoiceInputNotFoundException.class);

        verify(voiceInputRepository, never()).saveAndFlush(any(VoiceInput.class));
    }

    private static AccountContextService.AccountContext context(Long babyId) {
        return new AccountContextService.AccountContext(babyId, MEMBER_ID);
    }
}
