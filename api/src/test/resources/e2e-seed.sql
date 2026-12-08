-- Fixtures for disposable local e2e Postgres only; never import into Supabase.
INSERT INTO public.users (id, email, display_name, role) VALUES
('11111111-1111-1111-1111-111111111111', 'e2e-admin@example.test', 'Demo Administrator', 'ADMIN'),
('22222222-2222-2222-2222-222222222222', 'e2e-user@example.test', 'Demo Member', 'USER');

INSERT INTO public.catalog_parts (id, category, name, price) VALUES
('33333333-3333-3333-3333-333333333333', 'cpu', 'Demo CPU', 199.99),
('44444444-4444-4444-4444-444444444444', 'memory', 'Demo Memory', NULL);
INSERT INTO public.cpu_details (part_id, core_count)
VALUES ('33333333-3333-3333-3333-333333333333', 8);


-- Compatibility vertical slice: one two-slot board and one repeatable M.2 SSD.
INSERT INTO public.catalog_parts (id, category, name, price) VALUES
('55555555-5555-5555-5555-555555555555', 'motherboard', 'Demo Two Slot Board', 120.00),
('66666666-6666-6666-6666-666666666666', 'internal-hard-drive', 'Demo M2 SSD', 60.00);
INSERT INTO public.motherboard_details (part_id, m2_slot_count, m2_supported_sizes, m2_supported_interfaces, sata_port_count)
VALUES ('55555555-5555-5555-5555-555555555555', 2, ARRAY['2280'], ARRAY['NVME'], 4);
INSERT INTO public.internal_hard_drive_details (part_id, form_factor, interface)
VALUES ('66666666-6666-6666-6666-666666666666', 'M.2 2280', 'NVMe');
