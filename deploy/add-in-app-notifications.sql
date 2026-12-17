-- MySQL 8.4. 기존 DB에서는 add-baby-schedules.sql 적용 후 실행한다.
-- 일정과 수신 멤버가 같은 아기에 속하도록 복합 외래 키를 사용한다.
SET @schedule_pair_ddl = IF(
    EXISTS (SELECT 1 FROM information_schema.statistics
             WHERE table_schema = DATABASE() AND table_name = 'baby_schedules'
               AND index_name = 'uk_baby_schedule_pair'),
    'SELECT 1',
    'ALTER TABLE baby_schedules ADD UNIQUE KEY uk_baby_schedule_pair (baby_id, id)'
);
PREPARE schedule_pair_stmt FROM @schedule_pair_ddl;
EXECUTE schedule_pair_stmt;
DEALLOCATE PREPARE schedule_pair_stmt;

CREATE TABLE IF NOT EXISTS `in_app_notifications` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `baby_id` BIGINT NOT NULL,
    `recipient_member_id` BIGINT NOT NULL,
    `schedule_id` BIGINT NOT NULL,
    `event_type` VARCHAR(32) NOT NULL,
    `created_at` DATETIME NOT NULL,
    `read_at` DATETIME NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_notification_recipient_schedule` (`recipient_member_id`, `schedule_id`),
    KEY `idx_notification_inbox` (`baby_id`, `recipient_member_id`, `id`),
    KEY `idx_notification_unread` (`baby_id`, `recipient_member_id`, `read_at`),
    KEY `idx_notification_schedule` (`baby_id`, `schedule_id`),
    CONSTRAINT `fk_notification_recipient` FOREIGN KEY (`baby_id`, `recipient_member_id`)
        REFERENCES `baby_members` (`baby_id`, `id`),
    CONSTRAINT `fk_notification_schedule` FOREIGN KEY (`baby_id`, `schedule_id`)
        REFERENCES `baby_schedules` (`baby_id`, `id`)
);
