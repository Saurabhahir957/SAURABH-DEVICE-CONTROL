# SDC implementation roadmap

## Milestone 1 — Repository foundation
- [x] Responsive dark dashboard shell
- [x] Navigation and mobile sidebar
- [x] Environment-variable template
- [x] Security and setup documentation
- [x] Initial PostgreSQL schema and baseline RLS
- [x] GitHub Actions static validation

## Milestone 2 — Real identity and backend
- [ ] Supabase Auth integration
- [ ] Server-side admin role enforcement
- [ ] Device registration API
- [ ] Secure one-time pairing tokens
- [ ] Audit-event service

## Milestone 3 — Android companion
- [ ] Kotlin application structure
- [ ] User authentication and device pairing
- [ ] OS permission status reporting
- [ ] User-controlled media synchronization
- [ ] Visible camera/microphone session approval

## Milestone 4 — Production readiness
- [ ] WebRTC signaling and consent workflow
- [ ] Private media storage authorization
- [ ] Integration and security tests
- [ ] Deployment configuration and operational monitoring

A checkbox is marked complete only after the feature is implemented and verified. The initial SQL is a foundation and requires review/testing in a real Supabase project before production use.
