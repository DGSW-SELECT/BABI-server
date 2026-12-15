
CREATE TABLE IF NOT EXISTS `baby_schedules` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `baby_id` BIGINT NOT NULL,
    `author_member_id` BIGINT NOT NULL,
    `title` VARCHAR(100) NOT NULL,
    `scheduled_date` DATE NOT NULL,
    `scheduled_time` TIME NOT NULL,
    `memo` VARCHAR(500) NULL,
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    KEY `idx_baby_schedules_range` (`baby_id`, `scheduled_date`, `scheduled_time`, `id`),
    CONSTRAINT `fk_baby_schedules_baby` FOREIGN KEY (`baby_id`) REFERENCES `babies` (`id`),
    CONSTRAINT `fk_baby_schedules_author` FOREIGN KEY (`author_member_id`) REFERENCES `baby_members` (`id`)
);
