-- OJ Platform Database Init Script
-- This script runs automatically when the MySQL container starts for the first time

CREATE DATABASE IF NOT EXISTS oj_platform DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

USE oj_platform;

-- User table
CREATE TABLE IF NOT EXISTS `user` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `username` VARCHAR(50) NOT NULL,
    `password_hash` VARCHAR(255) NOT NULL,
    `email` VARCHAR(100) DEFAULT NULL,
    `role` VARCHAR(20) NOT NULL DEFAULT 'USER' COMMENT 'USER, ADMIN',
    `avatar_url` VARCHAR(500) DEFAULT NULL,
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `deleted` TINYINT NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_username` (`username`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- User statistics
CREATE TABLE IF NOT EXISTS `user_stat` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `user_id` BIGINT NOT NULL,
    `submission_count` INT NOT NULL DEFAULT 0,
    `ac_count` INT NOT NULL DEFAULT 0,
    `easy_ac` INT NOT NULL DEFAULT 0,
    `medium_ac` INT NOT NULL DEFAULT 0,
    `hard_ac` INT NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_user_id` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Problem table
CREATE TABLE IF NOT EXISTS `problem` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `title` VARCHAR(200) NOT NULL,
    `description` TEXT NOT NULL,
    `input_desc` TEXT,
    `output_desc` TEXT,
    `hint` TEXT,
    `difficulty` TINYINT NOT NULL DEFAULT 1 COMMENT '1=easy, 2=medium, 3=hard',
    `time_limit` INT NOT NULL DEFAULT 1000 COMMENT 'ms',
    `memory_limit` INT NOT NULL DEFAULT 256000 COMMENT 'KB',
    `creator_id` BIGINT NOT NULL,
    `is_public` TINYINT NOT NULL DEFAULT 1,
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `deleted` TINYINT NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_difficulty` (`difficulty`),
    KEY `idx_creator_id` (`creator_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Problem tag
CREATE TABLE IF NOT EXISTS `problem_tag` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `name` VARCHAR(50) NOT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_name` (`name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Problem-tag relation
CREATE TABLE IF NOT EXISTS `problem_tag_rel` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `problem_id` BIGINT NOT NULL,
    `tag_id` BIGINT NOT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_problem_tag` (`problem_id`, `tag_id`),
    KEY `idx_tag_id` (`tag_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Test case
CREATE TABLE IF NOT EXISTS `test_case` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `problem_id` BIGINT NOT NULL,
    `input_path` VARCHAR(500) NOT NULL,
    `output_path` VARCHAR(500) NOT NULL,
    `is_sample` TINYINT NOT NULL DEFAULT 0,
    `sort_order` INT NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_problem_id` (`problem_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Submission
CREATE TABLE IF NOT EXISTS `submission` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `user_id` BIGINT NOT NULL,
    `problem_id` BIGINT NOT NULL,
    `contest_id` BIGINT DEFAULT NULL,
    `language` VARCHAR(20) NOT NULL COMMENT 'JAVA, PYTHON, CPP, C, GO',
    `code` MEDIUMTEXT NOT NULL,
    `verdict` VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING, AC, WA, TLE, MLE, RE, CE, SE',
    `time_used` INT DEFAULT NULL COMMENT 'ms',
    `memory_used` INT DEFAULT NULL COMMENT 'KB',
    `error_msg` VARCHAR(500) DEFAULT NULL,
    `judge_detail` JSON DEFAULT NULL COMMENT 'per-testcase result',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    KEY `idx_user_id` (`user_id`),
    KEY `idx_problem_id` (`problem_id`),
    KEY `idx_contest_id` (`contest_id`),
    KEY `idx_verdict` (`verdict`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Contest
CREATE TABLE IF NOT EXISTS `contest` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `title` VARCHAR(200) NOT NULL,
    `description` TEXT,
    `start_time` DATETIME NOT NULL,
    `end_time` DATETIME NOT NULL,
    `type` VARCHAR(10) NOT NULL DEFAULT 'ACM' COMMENT 'ACM, OI',
    `status` VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING, RUNNING, ENDED',
    `creator_id` BIGINT NOT NULL,
    `is_public` TINYINT NOT NULL DEFAULT 1,
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `deleted` TINYINT NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_status` (`status`),
    KEY `idx_start_time` (`start_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Contest problem
CREATE TABLE IF NOT EXISTS `contest_problem` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `contest_id` BIGINT NOT NULL,
    `problem_id` BIGINT NOT NULL,
    `alias` VARCHAR(5) NOT NULL COMMENT 'A, B, C...',
    `sort_order` INT NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_contest_alias` (`contest_id`, `alias`),
    KEY `idx_contest_id` (`contest_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Contest registration
CREATE TABLE IF NOT EXISTS `contest_registration` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `contest_id` BIGINT NOT NULL,
    `user_id` BIGINT NOT NULL,
    `registered_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_contest_user` (`contest_id`, `user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Problem list (training)
CREATE TABLE IF NOT EXISTS `problem_list` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `title` VARCHAR(200) NOT NULL,
    `description` TEXT,
    `creator_id` BIGINT NOT NULL,
    `is_public` TINYINT NOT NULL DEFAULT 1,
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `deleted` TINYINT NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Problem list item
CREATE TABLE IF NOT EXISTS `problem_list_item` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `list_id` BIGINT NOT NULL,
    `problem_id` BIGINT NOT NULL,
    `sort_order` INT NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_list_id` (`list_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
