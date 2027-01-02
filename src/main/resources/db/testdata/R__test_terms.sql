-- local, dev에서만 실행하는 임시 약관. 최종 문구와 주소가 정해지면 db/migration에 1.0으로 넣는다
INSERT INTO terms (type, version, required, content_url, effective_at) VALUES
  ('SERVICE', '0.1', true, 'https://reply.example/terms/service', '2026-12-31T00:00:00+09:00'),
  ('PRIVACY', '0.1', true, 'https://reply.example/terms/privacy', '2026-12-31T00:00:00+09:00'),
  ('MARKETING', '0.1', false, 'https://reply.example/terms/marketing', '2026-12-31T00:00:00+09:00')
ON CONFLICT (type, version) DO NOTHING;
