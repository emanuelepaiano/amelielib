-- V1__baseline.sql — schema baseline for engine: mysql (OPS3 TAG3.2)
-- Baseline of the current schema, generated from the JPA entities
-- (snake_case columns per SpringPhysicalNamingStrategy). From here on the
-- schema is managed by Flyway; Hibernate runs with ddl-auto=validate.
-- MySQL types follow the Hibernate dialect: bigint auto_increment for
-- identity Long columns, varchar(n) for strings, bit(1) for booleans,
-- date, datetime(6).

create table app_user (
    id bigint auto_increment not null,
    username varchar(255) not null,
    salt varchar(255) not null,
    password_hash varchar(255) not null,
    role varchar(255) not null,
    active bit(1),
    avatar text,
    created_at datetime(6),
    primary key (id),
    constraint uk_app_user_username unique (username)
) engine=innodb;

create table book (
    id bigint auto_increment not null,
    title varchar(255),
    author varchar(255),
    isbn varchar(255),
    published_date date,
    genre varchar(255),
    status varchar(255),
    copies int,
    language varchar(255),
    description varchar(4000),
    location_id bigint,
    primary key (id)
) engine=innodb;

create table member (
    id bigint auto_increment not null,
    first_name varchar(255),
    last_name varchar(255),
    email varchar(255),
    phone varchar(255),
    street varchar(200),
    zip_code varchar(10),
    city varchar(100),
    province varchar(10),
    registration_date date,
    active bit(1) not null,
    primary key (id)
) engine=innodb;

create table loan (
    id bigint auto_increment not null,
    book_id bigint,
    member_id bigint,
    checkout_date date,
    due_date date,
    return_date date,
    status varchar(255),
    primary key (id)
) engine=innodb;

create table location (
    id bigint auto_increment not null,
    name varchar(100) not null,
    corridor varchar(100),
    primary key (id)
) engine=innodb;

create table tag (
    id bigint auto_increment not null,
    name varchar(50) not null,
    primary key (id),
    constraint uk_tag_name unique (name)
) engine=innodb;

create table book_tag (
    book_id bigint not null,
    tag_id bigint not null,
    primary key (book_id, tag_id),
    constraint fk_book_tag_book foreign key (book_id) references book (id),
    constraint fk_book_tag_tag foreign key (tag_id) references tag (id)
) engine=innodb;

create table assistant_conversation (
    id varchar(36) not null,
    user_id bigint not null,
    title varchar(200),
    created_at datetime(6) not null,
    updated_at datetime(6) not null,
    messages text,
    primary key (id)
) engine=innodb;

create table assistant_attachment (
    id varchar(36) not null,
    conversation_id varchar(36) not null,
    filename varchar(255) not null,
    content_type varchar(100) not null,
    size bigint not null,
    created_at datetime(6) not null,
    primary key (id)
) engine=innodb;
