-- 기존 계정은 Google 인증으로 접근할 수 없다. sub는 대소문자를 구분한다.
alter table users
    add column google_sub varchar(255) character set utf8mb4 collate utf8mb4_0900_bin,
    add constraint uk_users_google_sub unique (google_sub);
