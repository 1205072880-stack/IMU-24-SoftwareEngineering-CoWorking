-- Additive migration. Use the selected application database; existing tables are untouched.
CREATE TABLE IF NOT EXISTS forum_post (
    id BIGINT NOT NULL AUTO_INCREMENT,
    author_kind ENUM('user','employee') NOT NULL,
    author_id BIGINT NOT NULL,
    author_role ENUM('student','merchant') NOT NULL,
    request_key CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    category VARCHAR(24) NOT NULL,
    title VARCHAR(80) NOT NULL,
    content TEXT NOT NULL,
    pinned BOOLEAN NOT NULL DEFAULT FALSE,
    featured BOOLEAN NOT NULL DEFAULT FALSE,
    revision INT NOT NULL DEFAULT 1,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uq_forum_post_request (author_kind, author_id, request_key),
    KEY idx_forum_post_feed (pinned, created_at, id),
    KEY idx_forum_post_category (category, pinned, created_at, id),
    KEY idx_forum_post_week (created_at, category)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS forum_comment (
    id BIGINT NOT NULL AUTO_INCREMENT,
    post_id BIGINT NOT NULL,
    author_kind ENUM('user','employee') NOT NULL,
    author_id BIGINT NOT NULL,
    author_role ENUM('student','merchant') NOT NULL,
    request_key CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    -- Keep a reference to a deleted parent so that other authors' replies remain readable.
    parent_id BIGINT NULL,
    content VARCHAR(600) NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uq_forum_comment_request (post_id, author_kind, author_id, request_key),
    KEY idx_forum_comment_post (post_id, id),
    CONSTRAINT fk_forum_comment_post FOREIGN KEY (post_id) REFERENCES forum_post (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS forum_like (
    post_id BIGINT NOT NULL,
    actor_kind ENUM('user','employee') NOT NULL,
    actor_id BIGINT NOT NULL,
    PRIMARY KEY (post_id, actor_kind, actor_id),
    KEY idx_forum_like_actor (actor_kind, actor_id, post_id),
    CONSTRAINT fk_forum_like_post FOREIGN KEY (post_id) REFERENCES forum_post (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS forum_bookmark (
    post_id BIGINT NOT NULL,
    actor_kind ENUM('user','employee') NOT NULL,
    actor_id BIGINT NOT NULL,
    PRIMARY KEY (post_id, actor_kind, actor_id),
    KEY idx_forum_bookmark_actor (actor_kind, actor_id, post_id),
    CONSTRAINT fk_forum_bookmark_post FOREIGN KEY (post_id) REFERENCES forum_post (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS forum_image (
    id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    post_id BIGINT NOT NULL,
    display_order TINYINT UNSIGNED NOT NULL,
    media_type VARCHAR(16) NOT NULL,
    image_data MEDIUMBLOB NOT NULL,
    PRIMARY KEY (id),
    KEY idx_forum_image_post (post_id, display_order),
    CONSTRAINT fk_forum_image_post FOREIGN KEY (post_id) REFERENCES forum_post (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS forum_report (
    id BIGINT NOT NULL AUTO_INCREMENT,
    post_id BIGINT NOT NULL,
    target_kind ENUM('post','comment') NOT NULL,
    target_id BIGINT NOT NULL,
    author_kind ENUM('user','employee') NOT NULL,
    author_id BIGINT NOT NULL,
    author_role ENUM('student','merchant') NOT NULL,
    reporter_kind ENUM('user','employee') NOT NULL,
    reporter_id BIGINT NOT NULL,
    reason VARCHAR(300) NOT NULL,
    excerpt VARCHAR(360) NOT NULL,
    status ENUM('pending','dismissed','removed','unavailable') NOT NULL DEFAULT 'pending',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    handled_at DATETIME NULL,
    handled_by BIGINT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uq_forum_report_actor (target_kind, target_id, reporter_kind, reporter_id),
    KEY idx_forum_report_queue (status, id),
    KEY idx_forum_report_post (post_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS forum_mute (
    actor_kind ENUM('user','employee') NOT NULL,
    actor_id BIGINT NOT NULL,
    reason VARCHAR(300) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    moderator_id BIGINT NOT NULL,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (actor_kind, actor_id),
    KEY idx_forum_mute_active (active, updated_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
