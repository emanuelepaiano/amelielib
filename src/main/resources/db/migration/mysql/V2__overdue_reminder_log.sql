-- V2__overdue_reminder_log.sql — OPS4 (TAG4.1): per-member cooldown log for
-- the scheduled overdue-loan email reminders (one row per actually SENT
-- reminder; a member is reminded at most once per configured interval).

create table overdue_reminder_log (
    id bigint auto_increment not null,
    member_id bigint not null,
    sent_at datetime(6) not null,
    primary key (id)
);
