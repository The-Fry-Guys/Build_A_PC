-- Social feature: build reviews and ratings.
-- Run this once against the Supabase database.
-- The application accesses the database through the Spring backend, so no
-- auth.uid()-based Supabase policies are defined here.

create table public.build_reviews (
    id uuid default gen_random_uuid() not null,
    build_id uuid not null,
    user_id uuid not null,
    rating integer not null,
    comment text not null,
    created_at timestamp with time zone default now() not null,
    constraint build_reviews_rating_check
        check (rating >= 1 and rating <= 10),
    constraint build_reviews_pkey
        primary key (id),
    constraint build_reviews_build_id_fkey
        foreign key (build_id)
        references public.pc_builds(id)
        on delete cascade,
    constraint build_reviews_user_id_fkey
        foreign key (user_id)
        references public.users(id)
        on delete cascade
);

create index build_reviews_build_id_idx
    on public.build_reviews using btree (build_id);

create index build_reviews_user_id_idx
    on public.build_reviews using btree (user_id);

alter table public.build_reviews enable row level security;
