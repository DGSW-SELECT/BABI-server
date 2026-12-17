package com.select.domain.handover.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record HandoverMemoCreateRequest(
        @NotBlank(message = "메모 내용을 입력해 주세요.")
        @Size(max = 1000, message = "메모는 1000자 이하로 입력해 주세요.")
        String content
) {
    public HandoverMemoCreateRequest {
        if (content != null) {
            content = content.strip();
            // 이모지 조합에 쓰이는 문자까지 지우지 않도록 메모 전체가 비어 보일 때만 거절한다.
            if (content.codePoints().noneMatch(HandoverMemoCreateRequest::isVisible)) {
                content = "";
            }
        }
    }

    private static boolean isVisible(int codePoint) {
        return switch (Character.getType(codePoint)) {
            case Character.CONTROL, Character.FORMAT, Character.SPACE_SEPARATOR,
                 Character.LINE_SEPARATOR, Character.PARAGRAPH_SEPARATOR,
                 Character.NON_SPACING_MARK, Character.ENCLOSING_MARK -> false;
            // 한글 채움 문자와 빈 점자 패턴은 문자·기호로 분류되지만 화면에는 공백으로 보인다.
            default -> codePoint != 0x115F && codePoint != 0x1160 && codePoint != 0x3164
                    && codePoint != 0xFFA0 && codePoint != 0x2800;
        };
    }
}
