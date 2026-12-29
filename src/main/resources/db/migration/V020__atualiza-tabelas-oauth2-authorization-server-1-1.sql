alter table oauth2_registered_client
    add column post_logout_redirect_uris varchar(1000) default null after redirect_uris;

alter table oauth2_authorization
    add column user_code_value blob default null,
    add column user_code_issued_at timestamp null default null,
    add column user_code_expires_at timestamp null default null,
    add column user_code_metadata blob default null,
    add column device_code_value blob default null,
    add column device_code_issued_at timestamp null default null,
    add column device_code_expires_at timestamp null default null,
    add column device_code_metadata blob default null;
