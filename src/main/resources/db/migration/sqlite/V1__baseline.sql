-- V1__baseline.sql — schema baseline for engine: sqlite (OPS3 TAG3.2)
-- Baseline of the current schema, generated from the JPA entities
-- (snake_case columns per SpringPhysicalNamingStrategy). From here on the
-- schema is managed by Flyway.
-- NOTE: Hibernate runs with ddl-auto=none on sqlite (not validate): the
-- sqlite-jdbc driver reports Types.INTEGER for every integral column
-- regardless of the declared type, so schema validation can never pass;
-- identity columns must stay `integer primary key` to work.
-- Types follow the Hibernate community dialect output: INTEGER for
-- identity ids, BIGINT for integral FKs/counts, VARCHAR(n) for strings,
-- BOOLEAN, DATE, TIMESTAMP, TEXT for unbounded text.

create table app_user (
    id integer,
    username varchar(255) not null,
    salt varchar(255) not null,
    password_hash varchar(255) not null,
    role varchar(255) not null check (role in ('ADMIN','OPERATOR')),
    active boolean,
    avatar TEXT,
    created_at timestamp,
    primary key (id),
    constraint uk_app_user_username unique (username)
);

create table book (
    id integer,
    title varchar(255),
    author varchar(255),
    isbn varchar(255),
    published_date date,
    genre varchar(255),
    status varchar(255) check (status in ('AVAILABLE','CHECKED_OUT','RETURNED')),
    copies integer,
    language varchar(255),
    description varchar(4000),
    location_id bigint,
    primary key (id)
);

create table member (
    id integer,
    first_name varchar(255),
    last_name varchar(255),
    email varchar(255),
    phone varchar(255),
    street varchar(200),
    zip_code varchar(10),
    city varchar(100),
    province varchar(10),
    registration_date date,
    active boolean not null,
    primary key (id)
);

create table loan (
    id integer,
    book_id bigint,
    member_id bigint,
    checkout_date date,
    due_date date,
    return_date date,
    status varchar(255) check (status in ('PENDING','RETURNED')),
    primary key (id)
);

create table location (
    id integer,
    name varchar(100) not null,
    corridor varchar(100),
    primary key (id)
);

create table tag (
    id integer,
    name varchar(50) not null,
    primary key (id),
    constraint uk_tag_name unique (name)
);

create table book_tag (
    book_id bigint not null,
    tag_id bigint not null,
    primary key (book_id, tag_id)
);

create table assistant_conversation (
    id varchar(36) not null,
    user_id bigint not null,
    title varchar(200),
    created_at timestamp not null,
    updated_at timestamp not null,
    messages TEXT,
    primary key (id)
);

create table assistant_attachment (
    id varchar(36) not null,
    conversation_id varchar(36) not null,
    filename varchar(255) not null,
    content_type varchar(100) not null,
    size bigint not null,
    created_at timestamp not null,
    primary key (id)
);
