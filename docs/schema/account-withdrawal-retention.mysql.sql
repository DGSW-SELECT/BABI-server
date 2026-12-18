-- Apply explicitly with the application stopped before enabling scheduled deletion.
-- Shared records retain their historical member row and no longer reference a deleted account.
ALTER TABLE babies DROP FOREIGN KEY fk_babies_created_by;
ALTER TABLE babies
    MODIFY COLUMN created_by_user_id BIGINT NULL,
    ADD CONSTRAINT fk_babies_created_by FOREIGN KEY (created_by_user_id) REFERENCES users (id);

ALTER TABLE baby_members DROP FOREIGN KEY fk_baby_members_user;
ALTER TABLE baby_members
    MODIFY COLUMN user_id BIGINT NULL,
    ADD CONSTRAINT fk_baby_members_user FOREIGN KEY (user_id) REFERENCES users (id);
