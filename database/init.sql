-- MoonTarot 数据库初始化(第 1 阶段:仅建库)
-- 表结构将在第 2 阶段补充。
-- 执行方式:mysql -u root -p < init.sql

CREATE DATABASE IF NOT EXISTS `moontarot`
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_unicode_ci;

USE `moontarot`;
