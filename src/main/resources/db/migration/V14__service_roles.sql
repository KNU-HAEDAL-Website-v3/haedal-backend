create table user_service_roles (
    user_id bigint not null,
    service_id varchar(32) not null,
    service_role varchar(20) not null,
    primary key (user_id, service_id),
    foreign key (user_id) references users(id) on delete cascade,
    constraint chk_service_id check (service_id in ('ONDAL','RENDAL','SCHEDULE','SECRETBOARD')),
    constraint chk_service_role check (service_role in ('SERVICE_ADMIN','SERVICE_OPERATOR'))
) default charset=utf8mb4 collate=utf8mb4_0900_bin;

insert into user_service_roles (user_id, service_id, service_role)
select id, 'ONDAL', 'SERVICE_ADMIN' from users where global_role = 'MAINTAINER' and status = 'ACTIVE';

alter table users drop check chk_users_global_role;
update users set global_role = case
    when status = 'ACTIVE' and global_role = 'ADMIN' then 'EXECUTIVE'
    else 'MEMBER' end;
alter table users add constraint chk_users_global_role check (global_role in ('MEMBER','EXECUTIVE','SUPER_ADMIN'));
