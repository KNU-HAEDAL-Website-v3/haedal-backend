-- 옹달샘은 게시글과 댓글 모두 작성자 정보를 보관하지 않는다.
create table secret_posts (
    id bigint auto_increment primary key,
    category varchar(10) not null,
    title varchar(80) not null,
    body varchar(1000) not null,
    created_at timestamp(6) not null default current_timestamp(6),
    index (category, id)
) default charset=utf8mb4 collate=utf8mb4_0900_bin;

create table secret_comments (
    id bigint auto_increment primary key,
    post_id bigint not null,
    body varchar(500) not null,
    created_at timestamp(6) not null default current_timestamp(6),
    index (post_id, id),
    foreign key (post_id) references secret_posts(id) on delete cascade
) default charset=utf8mb4 collate=utf8mb4_0900_bin;

create table schedules (
    id bigint auto_increment primary key,
    author_id bigint not null,
    title varchar(120) not null,
    category varchar(10) not null,
    start_date date not null,
    end_date date,
    start_time char(5),
    end_time char(5),
    description text,
    foreign key (author_id) references users(id),
    index (start_date, id)
) default charset=utf8mb4 collate=utf8mb4_0900_bin;
