-- Weaver-Girl plugin registry: initial schema.
-- Portable MySQL 8 DDL; Flyway owns every change after this file.

CREATE TABLE app_user (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    username      VARCHAR(64)  NOT NULL,
    display_name  VARCHAR(128) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    role          VARCHAR(16)  NOT NULL,
    enabled       BIT(1)       NOT NULL DEFAULT b'1',
    created_at    DATETIME(6)  NOT NULL,
    updated_at    DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_app_user_username (username)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE api_token (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    name         VARCHAR(80)  NOT NULL,
    prefix       VARCHAR(16)  NOT NULL,
    secret_hash  VARCHAR(64)  NOT NULL,
    owner_id     BIGINT       NOT NULL,
    scopes       VARCHAR(255) NOT NULL,
    last_used_at DATETIME(6)  NULL,
    expires_at   DATETIME(6)  NULL,
    revoked_at   DATETIME(6)  NULL,
    created_at   DATETIME(6)  NOT NULL,
    updated_at   DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_api_token_prefix (prefix),
    KEY idx_api_token_owner (owner_id),
    CONSTRAINT fk_api_token_owner FOREIGN KEY (owner_id) REFERENCES app_user (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE plugin (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    name          VARCHAR(64)  NOT NULL,
    artifact_name VARCHAR(128) NOT NULL,
    display_name  VARCHAR(160) NOT NULL,
    description   TEXT         NULL,
    category      VARCHAR(32)  NOT NULL,
    owner_team    VARCHAR(128) NULL,
    homepage      VARCHAR(512) NULL,
    status        VARCHAR(16)  NOT NULL,
    tags          VARCHAR(512) NULL,
    created_by    VARCHAR(64)  NOT NULL,
    created_at    DATETIME(6)  NOT NULL,
    updated_at    DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_plugin_name (name),
    KEY idx_plugin_category (category),
    KEY idx_plugin_status (status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE plugin_source (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    plugin_id     BIGINT       NULL,
    url           VARCHAR(512) NOT NULL,
    provider      VARCHAR(16)  NOT NULL,
    default_ref   VARCHAR(128) NULL,
    subdirectory  VARCHAR(256) NULL,
    note          VARCHAR(512) NULL,
    last_synced_at DATETIME(6) NULL,
    last_sync_status VARCHAR(16) NULL,
    last_sync_message TEXT      NULL,
    created_by    VARCHAR(64)  NOT NULL,
    created_at    DATETIME(6)  NOT NULL,
    updated_at    DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_plugin_source_url (url),
    KEY idx_plugin_source_plugin (plugin_id),
    CONSTRAINT fk_plugin_source_plugin FOREIGN KEY (plugin_id) REFERENCES plugin (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE artifact (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    sha256        VARCHAR(64)  NOT NULL,
    size_bytes    BIGINT       NOT NULL,
    filename      VARCHAR(256) NOT NULL,
    content_type  VARCHAR(128) NOT NULL,
    storage_key   VARCHAR(512) NOT NULL,
    downloads     BIGINT       NOT NULL DEFAULT 0,
    uploaded_by   VARCHAR(64)  NOT NULL,
    created_at    DATETIME(6)  NOT NULL,
    updated_at    DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_artifact_sha256 (sha256)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE verification_run (
    id              BIGINT      NOT NULL AUTO_INCREMENT,
    verdict         VARCHAR(8)  NOT NULL,
    format          VARCHAR(24) NOT NULL,
    summary         VARCHAR(512) NOT NULL,
    checks_json     MEDIUMTEXT  NOT NULL,
    extracted_json  MEDIUMTEXT  NULL,
    artifact_sha256 VARCHAR(64) NULL,
    engine_version  VARCHAR(32) NOT NULL,
    created_at      DATETIME(6) NOT NULL,
    updated_at      DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_verification_verdict (verdict)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE plugin_version (
    id                    BIGINT       NOT NULL AUTO_INCREMENT,
    plugin_id             BIGINT       NOT NULL,
    version               VARCHAR(64)  NOT NULL,
    channel               VARCHAR(16)  NOT NULL,
    status                VARCHAR(16)  NOT NULL,
    source_id             BIGINT       NULL,
    source_ref            VARCHAR(160) NULL,
    release_notes         TEXT         NULL,
    checksum_sha256       VARCHAR(64)  NULL,
    artifact_id           BIGINT       NULL,
    verification_run_id   BIGINT       NULL,
    verification_status   VARCHAR(8)   NOT NULL DEFAULT 'NONE',
    api_version           VARCHAR(32)  NULL,
    minimum_agent_version VARCHAR(32)  NULL,
    depends               VARCHAR(512) NULL,
    requires              VARCHAR(512) NULL,
    exports               VARCHAR(1024) NULL,
    target_frameworks     VARCHAR(512) NULL,
    capabilities          VARCHAR(1024) NULL,
    metadata_source       VARCHAR(16)  NOT NULL DEFAULT 'UNKNOWN',
    build_tool            VARCHAR(32)  NULL,
    java_target           VARCHAR(16)  NULL,
    published_at          DATETIME(6)  NULL,
    yanked_at             DATETIME(6)  NULL,
    verified_at           DATETIME(6)  NULL,
    created_by            VARCHAR(64)  NOT NULL,
    created_at            DATETIME(6)  NOT NULL,
    updated_at            DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_plugin_version (plugin_id, version),
    KEY idx_version_status (status),
    CONSTRAINT fk_version_plugin FOREIGN KEY (plugin_id) REFERENCES plugin (id),
    CONSTRAINT fk_version_source FOREIGN KEY (source_id) REFERENCES plugin_source (id),
    CONSTRAINT fk_version_artifact FOREIGN KEY (artifact_id) REFERENCES artifact (id),
    CONSTRAINT fk_version_verification FOREIGN KEY (verification_run_id) REFERENCES verification_run (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE plugin_set (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    slug        VARCHAR(64)  NOT NULL,
    name        VARCHAR(160) NOT NULL,
    description TEXT         NULL,
    owner       VARCHAR(64)  NOT NULL,
    created_at  DATETIME(6)  NOT NULL,
    updated_at  DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_plugin_set_slug (slug)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE plugin_set_item (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    set_id       BIGINT       NOT NULL,
    plugin_name  VARCHAR(64)  NOT NULL,
    version      VARCHAR(64)  NOT NULL,
    reason       VARCHAR(512) NULL,
    sort_order   INT          NOT NULL DEFAULT 0,
    created_at   DATETIME(6)  NOT NULL,
    updated_at   DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_set_item (set_id, plugin_name),
    CONSTRAINT fk_set_item_set FOREIGN KEY (set_id) REFERENCES plugin_set (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE audit_log (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    actor        VARCHAR(80)  NOT NULL,
    actor_type   VARCHAR(16)  NOT NULL,
    action       VARCHAR(64)  NOT NULL,
    target_type  VARCHAR(32)  NOT NULL,
    target_id    VARCHAR(64)  NULL,
    target_label VARCHAR(256) NULL,
    detail       TEXT         NULL,
    ip           VARCHAR(64)  NULL,
    created_at   DATETIME(6)  NOT NULL,
    updated_at   DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    KEY idx_audit_created (created_at),
    KEY idx_audit_target (target_type, target_id),
    KEY idx_audit_actor (actor)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
