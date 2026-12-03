CREATE TABLE IF NOT EXISTS guide_migration (
  version VARCHAR(64) PRIMARY KEY
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS scenic_spot (
  seq BIGINT AUTO_INCREMENT PRIMARY KEY,
  `id` VARCHAR(191) COLLATE utf8mb4_bin NOT NULL UNIQUE,
  `source_id` VARCHAR(191) COLLATE utf8mb4_bin NULL,
  `name` TEXT NULL,
  `area` TEXT NULL,
  `category` TEXT NULL,
  `summary` LONGTEXT NULL,
  `duration` BIGINT NULL,
  `tips` LONGTEXT NULL,
  `cultural_meaning` LONGTEXT NULL,
  `detail` LONGTEXT NULL,
  `open_info` LONGTEXT NULL,
  `source` LONGTEXT NULL,
  details JSON NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS tour_route (
  seq BIGINT AUTO_INCREMENT PRIMARY KEY,
  `id` VARCHAR(191) COLLATE utf8mb4_bin NOT NULL UNIQUE,
  `title` TEXT NULL,
  `theme` TEXT NULL,
  `duration` TEXT NULL,
  `description` LONGTEXT NULL,
  details JSON NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS knowledge_item (
  seq BIGINT AUTO_INCREMENT PRIMARY KEY,
  `id` VARCHAR(191) COLLATE utf8mb4_bin NOT NULL UNIQUE,
  `title` TEXT NULL,
  `area` TEXT NULL,
  `category` TEXT NULL,
  `content` LONGTEXT NULL,
  `source` LONGTEXT NULL,
  details JSON NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS avatar_profile (
  seq BIGINT AUTO_INCREMENT PRIMARY KEY,
  `id` VARCHAR(191) COLLATE utf8mb4_bin NOT NULL UNIQUE,
  `name` TEXT NULL,
  `title` TEXT NULL,
  `avatar` TEXT NULL,
  `voice` TEXT NULL,
  `style` TEXT NULL,
  `css_class` TEXT NULL,
  `rate` DOUBLE NULL,
  `pitch` DOUBLE NULL,
  `voice_slot` TEXT NULL,
  `tagline` TEXT NULL,
  details JSON NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS avatar_config (
  seq BIGINT AUTO_INCREMENT PRIMARY KEY,
  `id` VARCHAR(191) COLLATE utf8mb4_bin NOT NULL UNIQUE,
  `profile_id` VARCHAR(191) COLLATE utf8mb4_bin NULL,
  `avatar` TEXT NULL,
  `voice` TEXT NULL,
  `style` TEXT NULL,
  `updated_at` BIGINT NULL,
  details JSON NOT NULL,
  FOREIGN KEY (profile_id) REFERENCES avatar_profile(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS chat_interaction (
  seq BIGINT AUTO_INCREMENT PRIMARY KEY,
  `id` VARCHAR(191) COLLATE utf8mb4_bin NOT NULL UNIQUE,
  `time` BIGINT NULL,
  `session_id` VARCHAR(191) COLLATE utf8mb4_bin NULL,
  `query` LONGTEXT NULL,
  `answer` LONGTEXT NULL,
  `engine` TEXT NULL,
  `confidence` DOUBLE NULL,
  `latency_ms` BIGINT NULL,
  `emotion` TEXT NULL,
  `emotion_name` TEXT NULL,
  `feedback` TEXT NULL,
  `feedback_at` BIGINT NULL,
  `feedback_comment` TEXT NULL,
  details JSON NOT NULL,
  INDEX ix_chat_session_time (session_id, `time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS route_stop (
  route_id VARCHAR(191) COLLATE utf8mb4_bin NOT NULL,
  position INT NOT NULL,
  spot_id VARCHAR(191) COLLATE utf8mb4_bin NOT NULL,
  PRIMARY KEY (route_id, position),
  FOREIGN KEY (route_id) REFERENCES tour_route(id),
  FOREIGN KEY (spot_id) REFERENCES scenic_spot(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
