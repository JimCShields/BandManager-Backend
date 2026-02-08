# Band Manager MVP — Refined Technical Plan

## Overview

A web application for managing bands, members, events, setlists, and availability.
Users can belong to multiple bands, each with role-based access control (Admin, Editor, Viewer).
The system tracks scheduling, song repertoire, setlists, and cross-band availability.

---

## Technology Stack

| Layer | Technology |
|-------|-----------|
| Language | Java 21 |
| Framework | Spring Boot 3.4+ |
| Build | Gradle |
| Database | PostgreSQL |
| Migrations | Liquibase |
| Auth | Spring Security + JWT + Google OAuth 2.0 |
| Testing | JUnit 5, Mockito, Spring Boot Test, Testcontainers |

### Migration from Current Codebase

The existing codebase uses Maven, MongoDB, and Spring Boot 3.0.1 with only Song and Setlist
entities. The new plan requires PostgreSQL with a full relational schema, so we will rebuild on
the new stack. The existing Song/Setlist domain logic informs the new design but the code does
not carry over directly.

---

## Security Model (RBAC)

Three-tier role system **per band**:

| Role | Permissions |
|------|------------|
| **Admin** | Full CRUD on band, members, events, songs, setlists. Manage roles. Lock setlists. Send notifications. |
| **Editor** | Create/edit events, songs, setlists. Manage rosters. Cannot delete band or manage member roles. |
| **Viewer** | Read-only access to band data. Can manage own availability and confirm/decline event invitations. |

A user's **band role** (e.g., "Lead Guitar") is separate from their **admin role** (Admin/Editor/Viewer).

---

## Database Schema

### Core Tables

```
users
├── id (BIGSERIAL PK)
├── email (UNIQUE, NOT NULL)
├── username (UNIQUE, NOT NULL)
├── password_hash (nullable — null for OAuth-only users)
├── google_id (nullable — null for password-only users)
├── first_name
├── last_name
├── created_at (TIMESTAMP, DEFAULT NOW())
└── updated_at (TIMESTAMP, DEFAULT NOW())

bands
├── id (BIGSERIAL PK)
├── name (NOT NULL)
├── description
├── created_by (FK → users.id)
├── created_at
└── updated_at

roles
├── id (BIGSERIAL PK)
├── band_id (FK → bands.id)
├── name (NOT NULL)  -- e.g., "Lead Guitar", "Vocals", "Sound Tech"
└── UNIQUE(band_id, name)
```

### Membership & Access Control

```
band_members
├── id (BIGSERIAL PK)
├── band_id (FK → bands.id)
├── user_id (FK → users.id)
├── access_level (ENUM: ADMIN, EDITOR, VIEWER)
├── is_active (BOOLEAN, DEFAULT TRUE)
├── joined_at (TIMESTAMP, DEFAULT NOW())
└── UNIQUE(band_id, user_id)

member_roles  (band member ↔ role assignments)
├── id (BIGSERIAL PK)
├── band_member_id (FK → band_members.id)
├── role_id (FK → roles.id)
├── is_primary (BOOLEAN, DEFAULT FALSE)
├── assigned_at (TIMESTAMP, DEFAULT NOW())
└── UNIQUE(band_member_id, role_id)
```

### Songs & Setlists

```
genres
├── id (BIGSERIAL PK)
└── name (VARCHAR, UNIQUE, NOT NULL)  -- e.g., "Progressive Metal", "Jazz"

songs
├── id (BIGSERIAL PK)
├── title (NOT NULL)
├── artist
├── album
├── created_at
└── updated_at

song_genres
├── song_id (FK → songs.id)
├── genre_id (FK → genres.id)
└── PK(song_id, genre_id)

band_songs  (band-specific arrangement info)
├── id (BIGSERIAL PK)
├── band_id (FK → bands.id)
├── song_id (FK → songs.id)
├── song_key (VARCHAR)  -- band's arrangement key
├── tempo (INTEGER)     -- band's arrangement tempo
├── notes (TEXT)
├── usage_count (INTEGER, DEFAULT 0)
├── last_used (TIMESTAMP)
├── created_at
└── UNIQUE(band_id, song_id)

setlists
├── id (BIGSERIAL PK)
├── band_id (FK → bands.id)
├── name (NOT NULL)
├── is_locked (BOOLEAN, DEFAULT FALSE)
├── created_by (FK → users.id)
├── created_at
└── updated_at

setlist_items
├── id (BIGSERIAL PK)
├── setlist_id (FK → setlists.id)
├── band_song_id (FK → band_songs.id)
├── position (INTEGER, NOT NULL)
├── is_encore (BOOLEAN, DEFAULT FALSE)
├── transition_notes (TEXT)
├── UNIQUE(setlist_id, position)
└── UNIQUE(setlist_id, band_song_id)
```

### Events & Scheduling

```
events
├── id (BIGSERIAL PK)
├── band_id (FK → bands.id)
├── event_type (ENUM: GIG, REHEARSAL)
├── name (NOT NULL)
├── description
├── venue
├── start_time (TIMESTAMP, NOT NULL)
├── end_time (TIMESTAMP, NOT NULL)
├── created_by (FK → users.id)
├── created_at
└── updated_at

event_setlists  (which setlists are used at an event)
├── id (BIGSERIAL PK)
├── event_id (FK → events.id)
├── setlist_id (FK → setlists.id)
├── position (INTEGER)  -- ordering of sets (main, encore, etc.)
└── UNIQUE(event_id, setlist_id)

event_roster  (who's playing what at an event)
├── id (BIGSERIAL PK)
├── event_id (FK → events.id)
├── band_member_id (FK → band_members.id)
├── role_id (FK → roles.id, nullable)  -- gig-specific role override
├── status (ENUM: INVITED, CONFIRMED, DECLINED)
├── confirmed_at (TIMESTAMP)
├── UNIQUE(event_id, band_member_id)
```

### File Attachments (Charts / Leadsheets)

```
file_attachments
├── id (BIGSERIAL PK)
├── uploaded_by (FK → users.id)
├── file_name (VARCHAR, NOT NULL)      -- original filename
├── storage_key (VARCHAR, NOT NULL)    -- path/key in object storage
├── content_type (VARCHAR, NOT NULL)   -- MIME type (application/pdf, image/png, etc.)
├── file_size (BIGINT, NOT NULL)       -- bytes
├── created_at
└── updated_at
```

Attachments are linked to songs or band_songs via junction tables:

```
song_attachments
├── song_id (FK → songs.id)
├── file_attachment_id (FK → file_attachments.id)
└── PK(song_id, file_attachment_id)

band_song_attachments  (band-specific charts, e.g., custom arrangement)
├── band_song_id (FK → band_songs.id)
├── file_attachment_id (FK → file_attachments.id)
└── PK(band_song_id, file_attachment_id)
```

Design rationale: Two junction tables because some charts are universal to a song (original
leadsheet) while others are specific to a band's arrangement (transposed chart, custom notation).

### Band Invitations

```
band_invitations
├── id (BIGSERIAL PK)
├── band_id (FK → bands.id)
├── email (VARCHAR, NOT NULL)          -- invitee email
├── invited_by (FK → users.id)
├── access_level (ENUM: ADMIN, EDITOR, VIEWER)
├── token (VARCHAR, UNIQUE, NOT NULL)  -- secure random token for invite link
├── status (ENUM: PENDING, ACCEPTED, DECLINED, EXPIRED)
├── expires_at (TIMESTAMP, NOT NULL)
├── created_at
└── updated_at
```

### Availability

```
member_unavailability
├── id (BIGSERIAL PK)
├── user_id (FK → users.id)  -- user-level, not band-level
├── event_id (FK → events.id, nullable)  -- auto-created from gig confirmation
├── start_time (TIMESTAMP, NOT NULL)
├── end_time (TIMESTAMP, NOT NULL)
├── is_all_day (BOOLEAN, DEFAULT FALSE)
├── reason (TEXT)
├── created_at
└── updated_at
```

---

## Phased Implementation Plan

### Phase 1: Project Foundation

Re-initialize the project on the new stack. Goal: a running Spring Boot app with PostgreSQL,
Liquibase, and a basic health endpoint.

**Tasks:**
- [ ] 1.1 Initialize Gradle-based Spring Boot 3.4+ project (Java 24)
  - Dependencies: Spring Web, Spring Data JPA, Spring Security, OAuth2 Client,
    PostgreSQL driver, Liquibase, Lombok, spring-boot-starter-test, Testcontainers
- [ ] 1.2 Configure `application.properties` / `application.yml`
  - PostgreSQL connection (db: `bandmanager`, user/pass: `bandmanager/bandmanager`)
  - Hibernate DDL: `validate`
  - Liquibase master changelog path
- [ ] 1.3 Create Liquibase master changelog and initial migration
  - Tables: `users`, `bands`, `roles`, `band_members`, `member_roles`
  - Indexes, constraints, enum types
- [ ] 1.4 Create JPA entities for the above tables
- [ ] 1.5 Verify app starts, connects to PostgreSQL, and Liquibase runs migrations
- [ ] 1.6 Write basic integration test (context loads, DB connection works)

### Phase 2: Authentication & User Management

**Tasks:**
- [ ] 2.1 Implement user registration endpoint (`POST /api/v1/auth/register`)
  - Email/password, with bcrypt hashing
  - Input validation (email format, password strength)
- [ ] 2.2 Implement login endpoint (`POST /api/v1/auth/login`)
  - Returns JWT token
- [ ] 2.3 Configure JWT filter in Spring Security filter chain
  - Token validation, user principal extraction
- [ ] 2.4 Configure Google OAuth 2.0 login flow
  - On successful OAuth, find-or-create user, issue JWT
- [ ] 2.5 User profile endpoints (`GET /PUT /api/v1/users/me`)
- [ ] 2.6 Write tests for auth flows (registration, login, JWT validation, OAuth)

### Phase 3: Band & Member Management

**Tasks:**
- [ ] 3.1 Liquibase migration for remaining tables (`band_invitations`, if not in Phase 1)
- [ ] 3.2 Band CRUD endpoints (`/api/v1/bands`)
  - Creating a band auto-assigns creator as ADMIN member
- [ ] 3.3 Email service integration (SendGrid or similar)
  - Configure email sending for invitation flow
  - Email templates for band invitations
- [ ] 3.4 Invitation flow endpoints (`/api/v1/bands/{bandId}/invitations`)
  - Admin sends invite → system emails a secure link to invitee
  - Invitee clicks link → registers (if new user) or logs in → accepts invite
  - Invite expiration and status tracking (PENDING/ACCEPTED/DECLINED/EXPIRED)
- [ ] 3.5 Member management endpoints (`/api/v1/bands/{bandId}/members`)
  - List members, update access level (ADMIN only)
  - Remove member (ADMIN only, soft-delete via is_active)
- [ ] 3.6 Role management endpoints (`/api/v1/bands/{bandId}/roles`)
  - CRUD for band-specific roles (e.g., "Lead Guitar")
  - Assign/remove roles to members
- [ ] 3.7 Implement RBAC authorization checks
  - Custom `@PreAuthorize` or method-security for Admin/Editor/Viewer checks
  - Band-scoped: user must be active member with sufficient access level
- [ ] 3.8 Write tests for band CRUD, invitation flow, member management, and RBAC

### Phase 4: Songs, Setlists & File Attachments

**Tasks:**
- [ ] 4.1 Liquibase migration for `genres`, `songs`, `song_genres`, `band_songs`,
  `setlists`, `setlist_items`, `file_attachments`, `song_attachments`,
  `band_song_attachments`
- [ ] 4.2 Genre management endpoints (`/api/v1/genres`)
  - List all genres (for autocomplete/picker UI)
  - Create new genre (auto-created when adding songs, or explicitly)
- [ ] 4.3 Song management endpoints (`/api/v1/bands/{bandId}/songs`)
  - Add song to band repertoire (creates `song` + `band_songs` entry)
  - Assign genres to songs
  - Update band-specific arrangement details (key, tempo, notes)
  - Remove song from repertoire
  - Search/filter songs (by title, artist, genre)
- [ ] 4.4 File upload endpoints (`/api/v1/bands/{bandId}/songs/{songId}/files`)
  - Upload charts, leadsheets, sheet music (PDF, PNG, JPG)
  - Attach to song (universal) or band_song (band-specific arrangement)
  - Download/view file
  - Delete file (Editor+ or uploader)
  - File size limits, content-type validation
- [ ] 4.5 Configure file storage (S3 for production, local filesystem for dev)
- [ ] 4.6 Setlist CRUD endpoints (`/api/v1/bands/{bandId}/setlists`)
  - Create setlist with ordered items
  - Reorder items, add/remove songs
  - Lock/unlock (ADMIN only)
  - Editors cannot modify locked setlists
- [ ] 4.7 Song usage tracking
  - Increment `usage_count` and `last_used` when a song appears in a completed event
- [ ] 4.8 Write tests for song, genre, file upload, and setlist operations

### Phase 5: Events & Scheduling

**Tasks:**
- [ ] 5.1 Liquibase migration for `events`, `event_setlists`, `event_roster`
- [ ] 5.2 Event CRUD endpoints (`/api/v1/bands/{bandId}/events`)
  - Distinguish GIG vs REHEARSAL
  - On creation: auto-populate roster with active band members in their primary roles
  - Check roster against member unavailability
- [ ] 5.3 Roster management endpoints (`/api/v1/bands/{bandId}/events/{eventId}/roster`)
  - Add/remove members, override gig-specific roles
  - Members confirm/decline invitations
- [ ] 5.4 Event-setlist association endpoints
  - Assign setlists to events, set ordering
- [ ] 5.5 Write tests for event CRUD, roster management, availability checks

### Phase 6: Availability & Cross-Band Sync

**Tasks:**
- [ ] 6.1 Liquibase migration for `member_unavailability`
- [ ] 6.2 Unavailability CRUD endpoints (`/api/v1/users/me/unavailability`)
  - Create/update/delete personal unavailability blocks
  - Support all-day and time-range entries
- [ ] 6.3 Auto-create unavailability on gig confirmation
  - When a member confirms a GIG, create an unavailability record covering that event's
    time window. This is visible across all of the user's bands.
- [ ] 6.4 Availability-aware event queries
  - When fetching events, include member availability data
  - Flag scheduling conflicts
- [ ] 6.5 Write tests for availability CRUD, auto-creation, cross-band visibility

### Phase 7: Notifications (Future)

Deferred from MVP unless time permits. Email service is already integrated in Phase 3
for invitations; this phase extends it to event-driven notifications.

- [ ] 7.1 SMS service integration (Twilio or similar)
- [ ] 7.2 Email notifications for event creation/updates, roster changes
- [ ] 7.3 Scheduled event reminders (cron-based)
- [ ] 7.4 Manual notification trigger endpoint (Admin/Editor)
- [ ] 7.5 User notification preferences (opt-in/out per channel)

### Phase 8: Frontend (Separate Repo)

The frontend is a React SPA. This will likely live in a separate repository.
Listing for completeness but not implemented in this backend project.

- [ ] 8.1 React project setup with routing
- [ ] 8.2 Auth pages (login, register, Google sign-in)
- [ ] 8.3 Band management UI
- [ ] 8.4 Calendar views (band calendar, personal calendar)
- [ ] 8.5 Event creation/editing with roster management
- [ ] 8.6 Song repertoire and setlist builder
- [ ] 8.7 Responsive design

### Phase 9: Deployment & DevOps (Future)

- [ ] 9.1 CORS configuration (already partially done)
- [ ] 9.2 Docker containerization
- [ ] 9.3 CI/CD pipeline

---

## API Endpoint Summary

| Method | Path | Access | Description |
|--------|------|--------|-------------|
| POST | `/api/v1/auth/register` | Public | Register with email/password |
| POST | `/api/v1/auth/login` | Public | Login, receive JWT |
| GET | `/api/v1/auth/oauth2/google` | Public | Google OAuth flow |
| GET | `/api/v1/users/me` | Authenticated | Get own profile |
| PUT | `/api/v1/users/me` | Authenticated | Update own profile |
| GET/POST | `/api/v1/bands` | Authenticated | List/create bands |
| GET/PUT/DELETE | `/api/v1/bands/{id}` | Member/Admin | Get/update/delete band |
| GET | `/api/v1/bands/{id}/members` | Member | List members |
| PUT/DELETE | `/api/v1/bands/{id}/members/{mid}` | Admin | Update/remove member |
| POST | `/api/v1/bands/{id}/invitations` | Admin | Send invite email |
| POST | `/api/v1/invitations/{token}/accept` | Public (token) | Accept invitation |
| POST | `/api/v1/invitations/{token}/decline` | Public (token) | Decline invitation |
| GET/POST | `/api/v1/bands/{id}/roles` | Admin | List/create roles |
| GET | `/api/v1/genres` | Authenticated | List genres (autocomplete) |
| GET/POST | `/api/v1/bands/{id}/songs` | Editor+ | List/add songs |
| PUT/DELETE | `/api/v1/bands/{id}/songs/{sid}` | Editor+ | Update/remove song |
| POST | `/api/v1/bands/{id}/songs/{sid}/files` | Editor+ | Upload chart/leadsheet |
| GET | `/api/v1/bands/{id}/songs/{sid}/files/{fid}` | Member | Download file |
| DELETE | `/api/v1/bands/{id}/songs/{sid}/files/{fid}` | Editor+/Owner | Delete file |
| GET/POST | `/api/v1/bands/{id}/setlists` | Editor+ | List/create setlists |
| GET/PUT/DELETE | `/api/v1/bands/{id}/setlists/{slid}` | Editor+/Admin lock | Manage setlists |
| GET/POST | `/api/v1/bands/{id}/events` | Editor+ | List/create events |
| GET/PUT/DELETE | `/api/v1/bands/{id}/events/{eid}` | Editor+ | Manage events |
| GET/PUT | `/api/v1/bands/{id}/events/{eid}/roster` | Editor+ | Manage roster |
| POST | `/api/v1/bands/{id}/events/{eid}/roster/respond` | Member | Confirm/decline |
| GET/POST | `/api/v1/users/me/unavailability` | Authenticated | Manage availability |
| PUT/DELETE | `/api/v1/users/me/unavailability/{uid}` | Authenticated | Update/delete block |

---

## Design Decisions

1. **Genres on songs:** Normalized table (`genres` + `song_genres` junction table).
   Provides data integrity, prevents typos/duplicates, and enables a genre-picker UI
   with autocomplete. Standard many-to-many pattern consistent with the rest of the schema.
2. **Invitation flow:** Full email-invite flow. Admin sends invite by email address →
   system sends email with invite link → recipient registers (if new) and accepts →
   added to band. Requires email service integration (moved from Phase 7 into Phase 3).
3. **Song deduplication:** Global `songs` table with band-specific `band_songs` linking table,
   so the same song can exist in multiple bands' repertoires.
4. **Recurring events:** Deferred from MVP. Can be added later with a recurrence rule column.
5. **File uploads (charts/leadsheets):** Core MVP feature. Members can upload PDF/image files
   for charts, leadsheets, and sheet music, attached to songs or band_songs. Stored in
   object storage (S3 or local filesystem for dev). See file_attachments schema below.
