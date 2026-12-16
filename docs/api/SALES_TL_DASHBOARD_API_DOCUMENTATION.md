# Sales TL Dashboard API Documentation (V60 / V61 / V62)

- **Repository:** `Blueantfinserv/blueant-crm-erp`
- **Branch:** `testing`
- **Base Commit:** `386db23d34a915b2367de0bbd75e053491eacbeb` (+ SM-TL Dashboard Enhancements)
- **Controller:** `com.blueant_crm_erp.meeting.controller.MeetingDashboardController` (`@RequestMapping("/v1/meetings/dashboard")`)
- **Context Path:** `/api` (`server.servlet.context-path` in `application.yaml`)
- **Base Path:** `/api/v1/meetings/dashboard`
- **Default Timezone:** `Asia/Kolkata` (`IST`, `DateTimeUtil.DEFAULT_ZONE`, `SalesDashboardDateUtil`, `JpaAuditingConfig.applicationClock()`, `JacksonConfig`)

---

## Table of Contents

1. [Discovered Endpoints Overview](#1-discovered-endpoints-overview)
2. [Global Conventions, Headers, Serialization & Errors](#2-global-conventions-headers-serialization--errors)
3. [Authorization, Roles & Hierarchy Scope Rules](#3-authorization-roles--hierarchy-scope-rules)
4. [Endpoint Specifications](#4-endpoint-specifications)
   - [4.1 POST `/api/v1/meetings/dashboard/summary`](#41-post-apiv1meetingsdashboardsummary)
   - [4.2 POST `/api/v1/meetings/dashboard/member-performance`](#42-post-apiv1meetingsdashboardmember-performance)
   - [4.3 POST `/api/v1/meetings/dashboard/team-performance`](#43-post-apiv1meetingsdashboardteam-performance)
   - [4.4 POST `/api/v1/meetings/dashboard/meetings`](#44-post-apiv1meetingsdashboardmeetings)
   - [4.5 POST `/api/v1/meetings/dashboard/prospects`](#45-post-apiv1meetingsdashboardprospects)
   - [4.6 POST `/api/v1/meetings/dashboard/conversions`](#46-post-apiv1meetingsdashboardconversions)
   - [4.7 POST `/api/v1/meetings/dashboard/pending-tasks`](#47-post-apiv1meetingsdashboardpending-tasks)
   - [4.8 POST `/api/v1/meetings/dashboard/weekly-meetings/prospects`](#48-post-apiv1meetingsdashboardweekly-meetingsprospects)
5. [Dashboard Metrics, Business Rules & `pendingTask` Contract](#5-dashboard-metrics-business-rules--pendingtask-contract)
   - [5.4 Backend-Owned `pendingTask` Contract & Deduplication Rules](#54-backend-owned-pendingtask-contract--deduplication-rules)
   - [5.5 SM-TL Dashboard Enhancements (Today's Task, Future 7 Days, Weekly Trends, Cumulative 1st–10th)](#55-sm-tl-dashboard-enhancements-todays-task-future-7-days-weekly-trends-cumulative-1st10th)
6. [Enum Reference](#6-enum-reference)
7. [Frontend Integration Guide](#7-frontend-integration-guide)

---

## 1. Discovered Endpoints Overview

Every endpoint in `MeetingDashboardController` is exposed as HTTP `POST` under `/api/v1/meetings/dashboard`:

| # | Method | Full URL | Status | Purpose |
|---|---|---|---|---|
| 1 | `POST` | `/api/v1/meetings/dashboard/summary` | Preserved + Enhanced (V60–V62) | Combined legacy meeting metrics, `ownMetrics`, plus additive `teamMetrics` and `ownDashboardMetrics` (`SalesScopeDashboardMetrics`). |
| 2 | `POST` | `/api/v1/meetings/dashboard/member-performance` | Preserved + Enhanced (V60–V62) | Flat list of individual `SALES_MANAGER` (`SM`) member performance rows with legacy meeting counts + new Sales Scope KPIs. |
| 3 | `POST` | `/api/v1/meetings/dashboard/team-performance` | Preserved + Enhanced (V60–V62) | `SM_TL` team-grouped summary + nested `members` array (authorized for `SM_TL`, `SM_HEAD`, `ADMIN`, `SUPER_ADMIN`). |
| 4 | `POST` | `/api/v1/meetings/dashboard/meetings` | Preserved + Enhanced (`smOnly` in V60) | Server-filtered, paginated, sorted list of Prospect Meetings (`PageResponse<MeetingSummaryResponse>`). |
| 5 | `POST` | `/api/v1/meetings/dashboard/prospects` | Enhanced | Server-filtered, paginated, sorted drill-down for eligible Prospects by bucket (`ALL`, `PENDING`, `OVERDUE`, `TODAYS_TASK`, `FUTURE_7_DAYS`, 30-day contact status, `FOUR_PLUS_MEETINGS`, `MIN_COMPLETED_MEETINGS`), enriched with active/last meeting & remarks details. |
| 6 | `POST` | `/api/v1/meetings/dashboard/conversions` | Enhanced | Server-filtered, paginated, sorted drill-down for **Clients Made** (`Lead -> CONVERTED` immutable event records), enriched with `clientId`, `clientCode`, `lastRemarks`, and `completedMeetingsCount`. |
| 7 | `POST` | `/api/v1/meetings/dashboard/pending-tasks` | **New (SM-TL Enhancement)** | Task-level paginated drill-down matching `pendingTask` (`taskScope = PENDING`) and `todaysTask` (`taskScope = TODAY`) with exact 1:1 `totalElements` parity. |
| 8 | `POST` | `/api/v1/meetings/dashboard/weekly-meetings/prospects` | **New (SM-TL Enhancement)** | Unique-prospect paginated drill-down matching `weeklyConductedProspectTrend` weekly bars (`COUNT(DISTINCT lead_id)` per week). |

> **Note on other repository controllers:** Separate pre-existing non-Sales-TL dashboard endpoints exist in `DashboardController` (`GET /api/v1/dashboards/summary`, `GET /api/v1/dashboards/pipeline`) and `LeadController` (`GET /api/v1/leads/dashboard`); those are outside the Sales TL Meeting Dashboard V60/V61/V62 implementation.

---

## 2. Global Conventions, Headers, Serialization & Errors

### 2.1 Base URLs & CORS
- **Local Dev:** `http://localhost:8080/api` (`springdoc.openapi.dev-url`)
- **Production:** `https://blueant-crm-erp.up.railway.app/api` (`springdoc.openapi.prod-url`)
- **CORS Allowed Methods:** `GET`, `POST`, `PUT`, `PATCH`, `DELETE`, `OPTIONS`
- **CORS Allowed Headers:** `Authorization`, `Content-Type`, `Accept`, `X-Requested-With`, `Cache-Control`
- **CORS Exposed Headers:** `X-Total-Count`, `X-Page-Number`, `X-Page-Size` (`PageResponse` bodies carry pagination metadata directly in JSON)

### 2.2 Required Request Headers
```http
Authorization: Bearer <jwt_access_token>
Content-Type: application/json
Accept: application/json
```
> All 6 endpoints declare `@RequestBody(required = false)`, so sending `{}` (or omitting the JSON body when no `Content-Type` conflict occurs) defaults all filter fields; sending `{}` with `Content-Type: application/json` is recommended for fetch/axios consistency.

### 2.3 JSON Date/Time Formats (`JacksonConfig`)
`JacksonConfig` sets timezone `Asia/Kolkata` and `WRITE_DATES_AS_TIMESTAMPS = false`:
- `LocalDate`: `"yyyy-MM-dd"` (e.g. `"2026-12-15"`)
- `LocalDateTime`: `"yyyy-MM-dd HH:mm:ss"` (e.g. `"2026-12-15 11:30:00"`)
- `LocalTime`: `"HH:mm:ss"` (e.g. `"14:30:00"`)
- Unknown JSON request properties are ignored (`FAIL_ON_UNKNOWN_PROPERTIES = false`).
- `ApiResponse<T>` has `@JsonInclude(JsonInclude.Include.NON_NULL)` (so `path` is omitted on success responses unless set). Nested DTO fields do not carry `@JsonInclude(NON_NULL)`, so nullable fields (for example `email`, `location`, `lastVerifiedDate`) may serialize as `null`.

### 2.4 Standard `ApiResponse<T>` Success Wrapper
```json
{
  "success": true,
  "status": 200,
  "message": "Request processed successfully.",
  "timestamp": "2026-12-15 12:35:00",
  "data": {}
}
```

### 2.5 Standard Error Responses
Different exception layers emit distinct JSON structures in this codebase:

1. **400 Bad Request — Domain / Pagination / Sort / Date Range Validation (`BadRequestException` via `GlobalExceptionHandler` -> `ApiError`)**
   Triggered when `fromDate > toDate`, `page < 0`, `size < 1` or `size > 100`, invalid `sort` key, negative/zero ID in `smEmployeeId`/`smTlEmployeeId`, or filter list exceeds `50` items:
   ```json
   {
     "timestamp": "2026-12-15 12:35:00",
     "status": 400,
     "error": "Bad Request",
     "errorCode": "BAD_REQUEST",
     "errorType": "VALIDATION",
     "message": "convertedDate fromDate cannot be after toDate.",
     "path": "/api/v1/meetings/dashboard/conversions",
     "method": "POST",
     "traceId": "4fa8b8f3d92b",
     "details": {}
   }
   ```

2. **400 Bad Request — Bean Validation (`@Valid` / `@Size` via `MethodArgumentNotValidException`)**
   ```json
   {
     "message": "Validation Failed",
     "errors": {
       "keyword": "Search keyword cannot exceed 100 characters."
     }
   }
   ```

3. **401 Unauthorized — Missing, Invalid, or Expired JWT (`JwtAuthenticationEntryPoint`)**
   ```json
   {
     "success": false,
     "status": 401,
     "error": "Unauthorized",
     "message": "Authentication is required to access this resource.",
     "path": "/api/v1/meetings/dashboard/summary",
     "timestamp": "2026-12-15 12:35:00"
   }
   ```

4. **403 Forbidden — Role, Authority, or Cross-Hierarchy Denial**
   When `@PreAuthorize` or `SalesHierarchyScopeResolver` throws `AccessDeniedException`, `GlobalExceptionHandler.handleAccessDeniedException` catches it and returns `ApiError`:
   ```json
   {
     "timestamp": "2026-12-15 12:35:00",
     "status": 403,
     "error": "Forbidden",
     "errorCode": "ACCESS_DENIED",
     "errorType": "AUTHORIZATION",
     "message": "Access Denied",
     "path": "/api/v1/meetings/dashboard/prospects",
     "method": "POST",
     "traceId": "9a21f4c7e110",
     "details": {}
   }
   ```
   *(If rejected at the Spring Security filter chain before `DispatcherServlet`, `JwtAccessDeniedHandler` returns `{"success":false,"status":403,"message":"You do not have permission to access this resource.","timestamp":"..."}`.)*

---

## 3. Authorization, Roles & Hierarchy Scope Rules

Access is enforced in two layers:
1. **Method security (`@PreAuthorize` on `MeetingDashboardController`)** checks JWT roles/authorities.
2. **Server-side hierarchy scope (`SalesHierarchyScopeResolver.resolveScope`)** loads the authenticated caller and reporting tree from `users` (`UserRepository`), ignoring frontend-claimed roles/team IDs and rejecting out-of-hierarchy `smEmployeeId`/`smEmployeeIds`/`smTlEmployeeId`/`smTlEmployeeIds` filters with HTTP `403`.

### 3.1 Caller Visibility Matrix

Only **active, non-deleted users** (`deleted = false`, `status = ACTIVE`, `accountEnabled = true`, `accountLocked = false`) with **active, non-deleted roles** (`role.deleted = false`, `role.status = ACTIVE`) are resolved as eligible members or callers. RM, SC, PC, and other non-sales-hierarchy roles are never included in `authorizedSms` or `authorizedSmTls`.

| Caller Role (`users.role.code`) | `authorizedEmployeeIds` (Combined Meetings / `smOnly=false`) | `authorizedSms` (`SM` Scope / `teamMetrics` / `totalMembers`) | `authorizedSmTls` (`team-performance`) | `ownDashboardMetrics` & `ownMetrics` |
|---|---|---|---|---|
| **`SALES_MANAGER` (`SM`)** | Caller only | `[caller]` (`totalMembers = 1`) | `[]` | Caller only |
| **`SM_TL`** | Caller + active direct-report `SALES_MANAGER`s | Active direct-report `SALES_MANAGER`s only (**caller TL excluded**) | `[caller TL]` | Caller TL only |
| **`SM_HEAD`** | Caller + active direct `SM_TL`s + active descendant `SALES_MANAGER`s under those TLs | Active descendant `SALES_MANAGER`s only (**caller Head & `SM_TL`s excluded**) | Active direct `SM_TL`s | Caller Head only |
| **`ADMIN` / `SUPER_ADMIN`** | Caller + all active `SM_HEAD`, `SM_TL`, `SALES_MANAGER` users | All active `SALES_MANAGER`s | All active `SM_TL`s | Caller Admin only |
| **Any other role** (e.g. `RM`, `SC`, `PC`) | **HTTP 403** (`AccessDeniedException`) | **HTTP 403** | **HTTP 403** | **HTTP 403** |

### 3.2 Filter Scope Validation Rules
- If a `SALES_MANAGER` passes `smTlEmployeeId` or `smTlEmployeeIds`: **HTTP 403** (`Sales Manager is not authorized to filter by SM_TL.`).
- If a `SALES_MANAGER` calls `POST /api/v1/meetings/dashboard/team-performance`: **HTTP 403** (`Sales Manager is not authorized to view team-level performance.`).
- If `SM_TL` or `SM_HEAD` passes any `smTlEmployeeId` / `smTlEmployeeIds` outside `authorizedSmTls`: **HTTP 403**.
- If any caller passes `smEmployeeId` / `smEmployeeIds` outside `authorizedEmployeeIds`: **HTTP 403**.
- Note for `ADMIN` / `SUPER_ADMIN`: even if `@PreAuthorize` grants access via authority, `SalesHierarchyScopeResolver` explicitly allows only `SALES_MANAGER`, `SM_TL`, `SM_HEAD`, `ADMIN`, `SUPER_ADMIN` (any custom role having only `MEETING_DASHBOARD_OWN` authority still hits `403` inside `SalesHierarchyScopeResolver`).

### 3.3 `smOnly` Default Differences Across Endpoints (Critical for Frontend)
| Endpoint | Default Scope (`smOnly` omitted) | When `smOnly: true` | When `smOnly: false` |
|---|---|---|---|
| `/summary` -> `teamMetrics` | Always `effectiveSmIds()` (SM-only) | Same | Same (`smOnly` does not alter `teamMetrics`) |
| `/summary` -> `ownDashboardMetrics` / `ownMetrics` | Caller only | Same | Same |
| `/summary` -> legacy `totalMeetings..clarificationMeetings` | `effectiveEmployeeIds()` (combined: includes caller TL/Head if no `smEmployeeIds` filter) | *Not applied to legacy counters* | Same |
| `/member-performance` | Always `effectiveSms()` (SM-only list) | N/A | N/A |
| `/team-performance` -> legacy counts | `smTl` + direct SMs | N/A | N/A |
| `/team-performance` -> Sales Scope counts (`totalLeads`, `conversions*`, etc.) | Direct SMs under each `SM_TL` (**excludes `smTl`**) | N/A | N/A |
| `/meetings` | Combined `effectiveEmployeeIds()` (**differs from `teamMetrics` if TL/Head has own meetings**) | **Matches `teamMetrics` SM scope (`effectiveSmIds()`)** | Combined `effectiveEmployeeIds()` |
| `/prospects` | **SM-only** (`smOnly` defaults to `true`, matches `teamMetrics`) | `effectiveSmIds()` | `effectiveEmployeeIds()` |
| `/conversions` | **SM-only** (`smOnly` defaults to `true`, matches `teamMetrics`) | `effectiveSmIds()` | `effectiveEmployeeIds()` |

---

## 4. Endpoint Specifications

### 4.1 POST `/api/v1/meetings/dashboard/summary`

1. **HTTP Method:** `POST`
2. **Exact URL:** `/api/v1/meetings/dashboard/summary`
3. **Purpose:** Returns caller identity metadata, legacy combined meeting totals, caller-only `ownMetrics`, team-level `teamMetrics` (`SalesScopeDashboardMetrics`), and caller-only `ownDashboardMetrics`.
4. **Authentication:** Required (`Bearer` JWT).
5. **Authorized Roles / Authorities:**
   `@PreAuthorize("hasAuthority('MEETING_DASHBOARD_OWN') or hasAnyRole('SALES_MANAGER', 'SM_TL', 'SM_HEAD', 'ADMIN', 'SUPER_ADMIN')")` + `SalesHierarchyScopeResolver`.
6. **Request Headers:** `Authorization: Bearer <token>`, `Content-Type: application/json`, `Accept: application/json`.
7. **Exact Request JSON:**
   ```json
   {
     "keyword": "Sharma",
     "fromDate": "2026-10-01",
     "toDate": "2026-12-15",
     "meetingStatus": null,
     "meetingStatuses": ["COMPLETED"],
     "verificationStatus": null,
     "verificationStatuses": [],
     "meetingTypes": [],
     "meetingModes": ["PHYSICAL", "ONLINE", "PHONE"],
     "meetingConducted": [],
     "smOnly": null,
     "smEmployeeId": null,
     "smEmployeeIds": [101, 102],
     "smTlEmployeeId": null,
     "smTlEmployeeIds": []
   }
   ```
   *(All fields optional; `{}` is valid for initial load.)*
8. **Request Fields (`MeetingDashboardRequest`):**
   | Field | Type | Required | Validation / Notes |
   |---|---|---|---|
   | `keyword` | `string` | Optional | `@Size(max = 100)`. Case-insensitive partial match across lead code/name/mobile/email (branch-dependent), meeting code, employee code/name. |
   | `fromDate` | `LocalDate` (`yyyy-MM-dd`) | Optional | Must be `<= toDate` if both provided. On `teamMetrics` / `ownDashboardMetrics`, applies **only** to `prospectsWithFourPlusMeetings`; on legacy top-level meeting counts, filters `meetings.meeting_date >= fromDate`. |
   | `toDate` | `LocalDate` (`yyyy-MM-dd`) | Optional | Must be `>= fromDate` if both provided. Applies to `prospectsWithFourPlusMeetings` and legacy `meetings.meeting_date <= toDate`. |
   | `meetingStatus` | `MeetingStatus` | Optional | Legacy meeting counters/list only. Merged with `meetingStatuses`. Ignored by `teamMetrics` & `ownDashboardMetrics`. |
   | `meetingStatuses` | `MeetingStatus[]` | Optional | `@Size(max = 50)`. Legacy meeting counters/list only. Ignored by `teamMetrics` & `ownDashboardMetrics`. |
   | `verificationStatus` | `VerificationStatus` | Optional | Legacy meeting counters/list only. Ignored by `teamMetrics` & `ownDashboardMetrics`. |
   | `verificationStatuses` | `VerificationStatus[]` | Optional | `@Size(max = 50)`. Legacy meeting counters/list only. Ignored by `teamMetrics` & `ownDashboardMetrics`. |
   | `meetingTypes` | `MeetingType[]` | Optional | `@Size(max = 50)`. Legacy meeting counters/list only. Ignored by `teamMetrics` & `ownDashboardMetrics`. |
   | `meetingModes` | `MeetingMode[]` | Optional | `@Size(max = 10)`. Filters both legacy meetings and `teamMetrics`/`ownDashboardMetrics` (`meetings`, `last30DaysContactStatus`, `prospectsWithFourPlusMeetings`). Restricted to eligible modes (`PHYSICAL`, `ONLINE`, `PHONE`). |
   | `meetingConducted` | `MeetingConductStatus[]` | Optional | `@Size(max = 10)`. Legacy meeting counters/list only. Ignored by `teamMetrics` & `ownDashboardMetrics`. |
   | `smOnly` | `Boolean` | Optional | Used by `/meetings`; ignored by `/summary`. |
   | `smEmployeeId` | `Long` | Optional | Must be `> 0` and within caller's authorized scope (`403` otherwise). |
   | `smEmployeeIds` | `Long[]` | Optional | `@Size(max = 50)`. Each non-null ID must be `> 0` and within caller's authorized scope (`403` otherwise). |
   | `smTlEmployeeId` | `Long` | Optional | Must be `> 0` and an authorized `SM_TL` (`403` for `SALES_MANAGER` or cross-hierarchy TL). |
   | `smTlEmployeeIds` | `Long[]` | Optional | `@Size(max = 50)`. Each non-null ID must be `> 0` and an authorized `SM_TL`. |
9. **Exact Successful Response JSON (`200 OK`):**
   ```json
   {
     "success": true,
     "status": 200,
     "message": "Request processed successfully.",
     "timestamp": "2026-12-15 12:35:00",
     "data": {
       "callerUserId": 42,
       "callerEmployeeCode": "SMTL001",
       "callerName": "Priya Verma",
       "callerRoleCode": "SM_TL",
       "authorizedEmployeeCount": 4,
       "authorizedTeamCount": 1,
       "totalMeetings": 38,
       "scheduledMeetings": 7,
       "completedMeetings": 24,
       "rescheduledMeetings": 2,
       "cancelledMeetings": 1,
       "noShowMeetings": 1,
       "notConductedMeetings": 3,
       "pendingVerificationMeetings": 5,
       "verifiedMeetings": 19,
       "rejectedMeetings": 1,
       "clarificationMeetings": 2,
       "ownMetrics": {
         "totalMeetings": 3,
         "scheduledMeetings": 1,
         "completedMeetings": 2,
         "rescheduledMeetings": 0,
         "cancelledMeetings": 0,
         "noShowMeetings": 0,
         "notConductedMeetings": 0,
         "pendingVerificationMeetings": 0,
         "verifiedMeetings": 2,
         "rejectedMeetings": 0,
         "clarificationMeetings": 0
       },
       "teamMetrics": {
         "totalMembers": 3,
         "totalLeads": 45,
         "pendingLeads": 36,
         "overdueLeads": 9,
         "pendingTask": 36,
         "todaysTask": 8,
         "future7DaysTask": 25,
         "meetings": {
           "today": 2,
           "thisWeek": 6,
           "thisMonth": 15,
           "lastMonth": 19,
           "monthlyTrend": [
             { "month": "2026-09", "label": "Sep 2026", "count": 12 },
             { "month": "2026-10", "label": "Oct 2026", "count": 18 },
             { "month": "2026-11", "label": "Nov 2026", "count": 19 },
             { "month": "2026-12", "label": "Dec 2026", "count": 15 }
           ]
         },
         "conversions": {
           "thisWeek": 1,
           "thisMonth": 4,
           "lastMonth": 6,
           "monthlyTrend": [
             { "month": "2026-09", "label": "Sep 2026", "count": 2 },
             { "month": "2026-10", "label": "Oct 2026", "count": 5 },
             { "month": "2026-11", "label": "Nov 2026", "count": 6 },
             { "month": "2026-12", "label": "Dec 2026", "count": 4 }
           ]
         },
         "last30DaysContactStatus": {
           "notMet": 14,
           "onceMet": 20,
           "twiceOrMoreMet": 11
         },
         "prospectsWithFourPlusMeetings": 5,
         "weeklyConversionTrend": [
           { "weekStart": "2026-11-01", "weekEnd": "2026-11-01", "label": "01 Nov 2026", "count": 0 },
           { "weekStart": "2026-11-02", "weekEnd": "2026-11-08", "label": "02 Nov - 08 Nov 2026", "count": 2 }
         ],
         "weeklyConductedProspectTrend": [
           { "weekStart": "2026-11-01", "weekEnd": "2026-11-01", "label": "01 Nov 2026", "count": 1 },
           { "weekStart": "2026-11-02", "weekEnd": "2026-11-08", "label": "02 Nov - 08 Nov 2026", "count": 12 }
         ],
         "cumulativeProspectMeetings": [
           { "threshold": 1, "label": "1st", "count": 31 },
           { "threshold": 2, "label": "2nd", "count": 22 },
           { "threshold": 3, "label": "3rd", "count": 11 },
           { "threshold": 4, "label": "4th", "count": 5 },
           { "threshold": 5, "label": "5th", "count": 3 },
           { "threshold": 6, "label": "6th", "count": 2 },
           { "threshold": 7, "label": "7th", "count": 1 },
           { "threshold": 8, "label": "8th", "count": 1 },
           { "threshold": 9, "label": "9th", "count": 0 },
           { "threshold": 10, "label": "10th", "count": 0 }
         ]
       },
       "ownDashboardMetrics": {
         "totalMembers": 1,
         "totalLeads": 2,
         "pendingLeads": 2,
         "overdueLeads": 0,
         "pendingTask": 2,
         "todaysTask": 1,
         "future7DaysTask": 1,
         "meetings": {
           "today": 0,
           "thisWeek": 1,
           "thisMonth": 2,
           "lastMonth": 0,
           "monthlyTrend": [
             { "month": "2026-09", "label": "Sep 2026", "count": 0 },
             { "month": "2026-10", "label": "Oct 2026", "count": 0 },
             { "month": "2026-11", "label": "Nov 2026", "count": 0 },
             { "month": "2026-12", "label": "Dec 2026", "count": 2 }
           ]
         },
         "conversions": {
           "thisWeek": 0,
           "thisMonth": 0,
           "lastMonth": 0,
           "monthlyTrend": [
             { "month": "2026-09", "label": "Sep 2026", "count": 0 },
             { "month": "2026-10", "label": "Oct 2026", "count": 0 },
             { "month": "2026-11", "label": "Nov 2026", "count": 0 },
             { "month": "2026-12", "label": "Dec 2026", "count": 0 }
           ]
         },
         "last30DaysContactStatus": {
           "notMet": 0,
           "onceMet": 2,
           "twiceOrMoreMet": 0
         },
         "prospectsWithFourPlusMeetings": 0,
         "weeklyConversionTrend": [],
         "weeklyConductedProspectTrend": [],
         "cumulativeProspectMeetings": [
           { "threshold": 1, "label": "1st", "count": 2 }
         ]
       }
     }
   }
   ```
10. **Response Field Descriptions (`MeetingDashboardSummaryResponse`):**
    - `callerUserId` (`long`), `callerEmployeeCode` (`string`), `callerName` (`string`), `callerRoleCode` (`string`): Authenticated caller details normalized without `ROLE_` prefix.
    - `authorizedEmployeeCount` (`int`), `authorizedTeamCount` (`int`): Full authorized hierarchy employee count (caller + reports) and authorized `SM_TL` team count.
    - `totalMeetings` .. `clarificationMeetings` (`long`): Legacy combined meeting counts across `effectiveEmployeeIds`.
    - `ownMetrics` (`OwnMeetingMetrics`): Caller-only subset of the same 11 legacy meeting counters.
    - `teamMetrics` (`SalesScopeDashboardMetrics`): Sales TL / Hierarchy aggregates strictly across `effectiveSms`:
      - `totalMembers` (`int`): Count of distinct eligible SMs in `effectiveSms`.
      - `totalLeads`, `pendingLeads`, `overdueLeads` (`long`): Eligible assigned prospect counts.
      - `pendingTask` (`long`): Non-overlapping sum of eligible non-overdue actionable leads without an active scheduled/rescheduled `FOLLOW_UP` meeting plus eligible active scheduled/rescheduled `FOLLOW_UP` meeting tasks on eligible non-overdue prospects (see [Section 5.4](#54-backend-owned-pendingtask-contract--deduplication-rules)).
      - `todaysTask` (`long`): Non-overlapping actionable tasks due today (IST) across eligible non-overdue prospects (`today_active_meeting_count`, or `1` when `has_active_task = 0` and `COALESCE(DATE(l.next_plan_date), COALESCE(l.assignment_date, DATE(l.assigned_at))) = today`).
      - `future7DaysTask` (`long`): Current eligible prospects with `0` completed conducted eligible meetings during the previous IST Monday–Sunday calendar week (`SalesDashboardDateUtil.previousWeekMonday`..`previousWeekSunday`).
      - `meetings` (`MeetingPeriodMetrics`): `today`, `thisWeek`, `thisMonth`, `lastMonth`, and 4-element `monthlyTrend`.
      - `conversions` (`ClientConversionMetrics`): `thisWeek`, `thisMonth`, `lastMonth`, and 4-element `monthlyTrend`.
      - `last30DaysContactStatus` (`ContactStatus30DaysMetrics`): `notMet`, `onceMet`, `twiceOrMoreMet`.
      - `prospectsWithFourPlusMeetings` (`long`): Eligible prospects with >= 4 completed eligible meetings.
      - `weeklyConversionTrend` (`WeeklyTrendPoint[]`): Chronological IST calendar weeks from `2026-11-01` (Week 1 partial Sunday `2026-11-01`, then `Mon..Sun`, current week capped at `today`) counting distinct conversions via `converted_at` + `converted_sales_person_id`.
      - `weeklyConductedProspectTrend` (`WeeklyTrendPoint[]`): Chronological IST calendar weeks from `2026-11-01` counting **unique prospects met per week** (`COUNT(DISTINCT m.lead_id)`) across `m.assigned_employee_id IN (:scopedIds)` so team rollups deduplicate multi-meeting and multi-SM touches on the same prospect within the same week.
      - `cumulativeProspectMeetings` (`CumulativeMeetingThresholdPoint[]`): 10 cumulative thresholds (`threshold` `1..10`, `label` `"1st".."10th"`) counting current eligible prospects with `>= threshold` completed conducted eligible meetings (prospects with > 10 count in all 10 bars).
    - `ownDashboardMetrics` (`SalesScopeDashboardMetrics`): Identical structure calculated strictly for `callerUserId` (`totalMembers = 1`).
11. **Pagination & Sorting:** Not paginated; single summary object.
12. **Error Responses:** `400` (`fromDate > toDate`, negative ID, list > 50, keyword > 100), `401`, `403`.
13. **Data Scope & Authorization:** See [Section 3](#3-authorization-roles--hierarchy-scope-rules).
14. **Frontend Example:** See [Section 7.2](#72-shared-api-client--initial-dashboard-load-typescript).

---

### 4.2 POST `/api/v1/meetings/dashboard/member-performance`

1. **HTTP Method:** `POST`
2. **Exact URL:** `/api/v1/meetings/dashboard/member-performance`
3. **Purpose:** Returns per-`SALES_MANAGER` metrics for each eligible SM in `scope.effectiveSms()`, ordered by `firstName ASC, lastName ASC, id ASC`.
4. **Authentication:** Required (`Bearer` JWT).
5. **Authorized Roles / Authorities:**
   `@PreAuthorize("hasAuthority('MEETING_TEAM_MEMBER_VIEW') or hasAuthority('MEETING_DASHBOARD_OWN') or hasAnyRole('SALES_MANAGER', 'SM_TL', 'SM_HEAD', 'ADMIN', 'SUPER_ADMIN')")`.
6. **Request Headers:** `Authorization: Bearer <token>`, `Content-Type: application/json`, `Accept: application/json`.
7. **Exact Request JSON:** Same `MeetingDashboardRequest` schema as `/summary` (e.g. `{}` or `{ "smTlEmployeeId": 42 }`).
8. **Request Fields:** Same as [4.1](#41-post-apiv1meetingsdashboardsummary) (`keyword`, `fromDate`/`toDate`, `meetingModes`, `smEmployeeId`/`Ids`, `smTlEmployeeId`/`Ids`, plus legacy meeting filters applied to legacy columns).
9. **Exact Successful Response JSON (`200 OK`):**
   ```json
   {
     "success": true,
     "status": 200,
     "message": "Request processed successfully.",
     "timestamp": "2026-12-15 12:35:00",
     "data": [
       {
         "employeeId": 101,
         "employeeCode": "SM101",
         "employeeName": "Aarav Mehta",
         "roleCode": "SALES_MANAGER",
         "reportingManagerId": 42,
         "totalMeetings": 16,
         "scheduledMeetings": 3,
         "completedMeetings": 11,
         "rescheduledMeetings": 1,
         "cancelledMeetings": 0,
         "noShowMeetings": 0,
         "notConductedMeetings": 1,
         "pendingVerificationMeetings": 2,
         "verifiedMeetings": 9,
         "rejectedMeetings": 0,
         "clarificationMeetings": 1,
         "totalLeads": 18,
         "pendingLeads": 15,
         "overdueLeads": 3,
         "pendingTask": 15,
         "todaysTask": 3,
         "future7DaysTask": 10,
         "completedMeetingsToday": 1,
         "completedMeetingsThisWeek": 3,
         "completedMeetingsThisMonth": 7,
         "completedMeetingsLastMonth": 8,
         "conversionsThisWeek": 1,
         "conversionsThisMonth": 2,
         "conversionsLastMonth": 3,
         "notMetLast30Days": 5,
         "onceMetLast30Days": 8,
         "twiceOrMoreMetLast30Days": 5,
         "prospectsWithFourPlusMeetings": 2
       }
     ]
   }
   ```
10. **Response Field Descriptions (`MemberMeetingPerformanceResponse`):**
    - `employeeId` (`long`), `employeeCode` (`string`), `employeeName` (`string`), `roleCode` (`string`, `"SALES_MANAGER"`), `reportingManagerId` (`long`).
    - Legacy counters (`totalMeetings` .. `clarificationMeetings`): Meeting counts assigned to this SM matching request filters.
    - Sales Scope KPIs (`totalLeads`, `pendingLeads`, `overdueLeads`, `pendingTask`, `todaysTask`, `future7DaysTask`, `completedMeetingsToday`, `completedMeetingsThisWeek`, `completedMeetingsThisMonth`, `completedMeetingsLastMonth`, `conversionsThisWeek`, `conversionsThisMonth`, `conversionsLastMonth`, `notMetLast30Days`, `onceMetLast30Days`, `twiceOrMoreMetLast30Days`, `prospectsWithFourPlusMeetings`): Exact per-SM breakdown corresponding to `/summary.data.teamMetrics`.
11. **Pagination & Sorting:** Unpaginated list sorted by `firstName ASC, lastName ASC, id ASC` (`UserRepository.findHierarchyMembersByManagerIdsAndRoleCodes`). Returns `[]` if caller has zero direct/filtered active SMs.
12. **Error Responses:** `400`, `401`, `403`.
13. **Data Scope & Authorization:** Returns only eligible `SALES_MANAGER` members (`scope.effectiveSms()`). Excludes caller `SM_TL`, `SM_HEAD`, inactive/locked users, and RM/SC/PC users. A `SALES_MANAGER` caller receives a 1-element list containing only themselves.
14. **Frontend Example:** See [Section 7.3](#73-member-and-team-performance).

---

### 4.3 POST `/api/v1/meetings/dashboard/team-performance`

1. **HTTP Method:** `POST`
2. **Exact URL:** `/api/v1/meetings/dashboard/team-performance`
3. **Purpose:** Returns `SM_TL`-grouped team aggregates with nested per-SM `members` breakdown. Intended primarily for `SM_TL` (single team entry) and `SM_HEAD` / `ADMIN` (one entry per authorized/filtered `SM_TL`).
4. **Authentication:** Required (`Bearer` JWT).
5. **Authorized Roles / Authorities:**
   `@PreAuthorize("hasAuthority('MEETING_DASHBOARD_TEAM') or hasAuthority('MEETING_DASHBOARD_HIERARCHY') or hasAuthority('MEETING_TL_MEMBER_VIEW') or hasAnyRole('SM_TL', 'SM_HEAD', 'ADMIN', 'SUPER_ADMIN')")` + service check blocking `SALES_MANAGER` (`403`).
6. **Request Headers:** `Authorization: Bearer <token>`, `Content-Type: application/json`, `Accept: application/json`.
7. **Exact Request JSON:** Same `MeetingDashboardRequest` schema (e.g. `{}` or `{ "smTlEmployeeIds": [42, 43] }`).
8. **Request Fields:** Same as [4.1](#41-post-apiv1meetingsdashboardsummary).
9. **Exact Successful Response JSON (`200 OK`):**
   ```json
   {
     "success": true,
     "status": 200,
     "message": "Request processed successfully.",
     "timestamp": "2026-12-15 12:35:00",
     "data": [
       {
         "smTlId": 42,
         "smTlEmployeeCode": "SMTL001",
         "smTlName": "Priya Verma",
         "memberCount": 3,
         "totalMeetings": 38,
         "scheduledMeetings": 7,
         "completedMeetings": 24,
         "rescheduledMeetings": 2,
         "cancelledMeetings": 1,
         "noShowMeetings": 1,
         "notConductedMeetings": 3,
         "pendingVerificationMeetings": 5,
         "verifiedMeetings": 19,
         "rejectedMeetings": 1,
         "clarificationMeetings": 2,
         "totalLeads": 45,
         "pendingLeads": 36,
         "overdueLeads": 9,
         "pendingTask": 36,
         "todaysTask": 8,
         "future7DaysTask": 25,
         "completedMeetingsToday": 2,
         "completedMeetingsThisWeek": 6,
         "completedMeetingsThisMonth": 15,
         "completedMeetingsLastMonth": 19,
         "conversionsThisWeek": 1,
         "conversionsThisMonth": 4,
         "conversionsLastMonth": 6,
         "notMetLast30Days": 14,
         "onceMetLast30Days": 20,
         "twiceOrMoreMetLast30Days": 11,
         "prospectsWithFourPlusMeetings": 5,
         "members": [
           {
             "employeeId": 101,
             "employeeCode": "SM101",
             "employeeName": "Aarav Mehta",
             "roleCode": "SALES_MANAGER",
             "reportingManagerId": 42,
             "totalMeetings": 16,
             "scheduledMeetings": 3,
             "completedMeetings": 11,
             "rescheduledMeetings": 1,
             "cancelledMeetings": 0,
             "noShowMeetings": 0,
             "notConductedMeetings": 1,
             "pendingVerificationMeetings": 2,
             "verifiedMeetings": 9,
             "rejectedMeetings": 0,
             "clarificationMeetings": 1,
             "totalLeads": 18,
             "pendingLeads": 15,
             "overdueLeads": 3,
             "pendingTask": 15,
             "completedMeetingsToday": 1,
             "completedMeetingsThisWeek": 3,
             "completedMeetingsThisMonth": 7,
             "completedMeetingsLastMonth": 8,
             "conversionsThisWeek": 1,
             "conversionsThisMonth": 2,
             "conversionsLastMonth": 3,
             "notMetLast30Days": 5,
             "onceMetLast30Days": 8,
             "twiceOrMoreMetLast30Days": 5,
             "prospectsWithFourPlusMeetings": 2
           }
         ]
       }
     ]
   }
   ```
10. **Response Field Descriptions (`TeamMeetingPerformanceResponse`):**
    - `smTlId` (`long`), `smTlEmployeeCode` (`string`), `smTlName` (`string`), `memberCount` (`int`, count of filtered direct `SALES_MANAGER`s in `members`).
    - Legacy counters (`totalMeetings` .. `clarificationMeetings`): Sum across the `SM_TL` (if in `effectiveEmployeeIds`) **plus** filtered direct SMs.
    - Sales Scope KPIs (`totalLeads` .. `prospectsWithFourPlusMeetings`, including `pendingTask`, `todaysTask`, `future7DaysTask`): Sum strictly across filtered direct SMs (`members`), **excluding** the `SM_TL`'s own prospects/conversions/meetings.
    - `members`: `List<MemberMeetingPerformanceResponse>` containing each eligible direct SM under `smTlId`.
11. **Pagination & Sorting:** Unpaginated list ordered by `effectiveSmTls` (`firstName ASC, lastName ASC, id ASC` from DB; for `SM_TL` caller, `[caller]`).
12. **Error Responses:** `400`, `401`, **`403`** (explicitly thrown if caller role is `SALES_MANAGER`, or on cross-hierarchy filter).
13. **Data Scope & Authorization:** Allowed for `SM_TL`, `SM_HEAD`, `ADMIN`, `SUPER_ADMIN` only.
14. **Frontend Example:** See [Section 7.3](#73-member-and-team-performance).

---

### 4.4 POST `/api/v1/meetings/dashboard/meetings`

1. **HTTP Method:** `POST`
2. **Exact URL:** `/api/v1/meetings/dashboard/meetings?page=0&size=20&sort=meetingDate,desc`
3. **Purpose:** Server-filtered, paginated meeting list drill-down (used for Today / This Week / This Month / Last Month completed meetings, or filtered meeting statuses).
4. **Authentication:** Required (`Bearer` JWT).
5. **Authorized Roles / Authorities:**
   `@PreAuthorize("hasAuthority('MEETING_DASHBOARD_OWN') or hasAnyRole('SALES_MANAGER', 'SM_TL', 'SM_HEAD', 'ADMIN', 'SUPER_ADMIN')")`.
6. **Request Headers:** `Authorization: Bearer <token>`, `Content-Type: application/json`, `Accept: application/json`.
7. **Exact Request JSON (Completed Meetings Drill-Down Matching `teamMetrics.meetings`):**
   ```json
   {
     "fromDate": "2026-12-01",
     "toDate": "2026-12-15",
     "meetingStatuses": ["COMPLETED"],
     "meetingConducted": ["CONDUCTED"],
     "meetingModes": ["PHYSICAL", "ONLINE", "PHONE"],
     "smOnly": true,
     "keyword": ""
   }
   ```
8. **Request Fields:** `MeetingDashboardRequest` (same schema as `/summary`).
   - **Important `smOnly` parity flag:** Send `"smOnly": true` along with `"meetingStatuses": ["COMPLETED"]` and `"meetingConducted": ["CONDUCTED"]` when drilling down from `teamMetrics.meetings.*` so `totalElements` excludes `SM_TL` / `SM_HEAD` own meetings and non-conducted records.
   - Keyword search matches `meetingCode`, `lead.clientName`, `lead.leadCode`, `lead.mobileNumber`, `assignedEmployee.employeeCode`, `firstName`, `lastName`, and `TRIM(CONCAT(COALESCE(firstName,''), ' ', COALESCE(lastName,'')))` (safe when `lastName` is SQL `NULL`).
9. **Exact Successful Response JSON (`200 OK`):**
   ```json
   {
     "success": true,
     "status": 200,
     "message": "Request processed successfully.",
     "timestamp": "2026-12-15 12:35:00",
     "data": {
       "content": [
         {
           "id": 912,
           "meetingCode": "BA-MTG-2026-000912",
           "meetingNumber": 1,
           "meetingType": "FOLLOW_UP",
           "meetingTitle": "First Follow-up Discussion",
           "meetingStatus": "COMPLETED",
           "meetingDate": "2026-12-15",
           "meetingTime": "11:00:00",
           "nextMeetingDate": "2026-12-22",
           "nextMeetingTime": "15:00:00",
           "aloneWith": "SELF",
           "personName": null,
           "position": null,
           "clientName": "Rohan Sharma",
           "mobileNumber": "9876543210",
           "leadId": 504,
           "leadCode": "LD000504",
           "assignedEmployeeId": 101,
           "employeeCode": "SM101",
           "assignedEmployeeName": "Aarav Mehta",
           "assignedEmployeeFullName": "Aarav Mehta",
           "employeeRole": "SM",
           "meetingMode": "PHYSICAL",
           "meetingWith": "Client & Spouse",
           "location": "Mumbai - Andheri West",
           "createdAt": "2026-12-10 09:30:00",
           "updatedAt": "2026-12-15 11:45:00",
           "verificationStatus": "PENDING",
           "verifiedBy": null,
           "verifiedAt": null,
           "rejectionReason": null,
           "verificationRemarks": null,
           "meetingRemarks": "Requested SIP + term proposal",
           "meetingConducted": "CONDUCTED"
         }
       ],
       "pageNumber": 0,
       "pageSize": 20,
       "totalElements": 15,
       "totalPages": 1,
       "first": true,
       "last": true,
       "hasNext": false,
       "hasPrevious": false,
       "empty": false,
       "sort": "meetingDate: DESC,id: DESC"
     }
   }
   ```
10. **Response Field Descriptions:**
    `PageResponse<MeetingSummaryResponse>` wrapping `MeetingSummaryResponse`: `id`, `meetingCode`, `meetingNumber` (`0`=Intro, `1`=First, `2`=Second...), `meetingType`, `meetingTitle`, `meetingStatus`, `meetingDate`, `meetingTime`, `nextMeetingDate`, `nextMeetingTime`, `aloneWith`, `personName`, `position`, `clientName`, `mobileNumber`, `leadId`, `leadCode`, `assignedEmployeeId`, `employeeCode`, `assignedEmployeeName`, `assignedEmployeeFullName`, `employeeRole`, `meetingMode`, `meetingWith`, `location`, `createdAt`, `updatedAt`, `verificationStatus`, `verifiedBy`, `verifiedAt`, `rejectionReason`, `verificationRemarks`, `meetingRemarks`, `meetingConducted`.
11. **Pagination & Sorting (`Pageable` Binding):**
    - **Binding mechanism:** **URL query-parameter-based** via Spring MVC `Pageable` (`?page=0&size=20&sort=meetingDate,desc`), NOT request-body-based.
    - Query params: `page` (default `0`, must be `>= 0`), `size` (default `20`, must be `1..100`), `sort` (repeatable `field,asc|desc`).
    - Default sort when omitted: `meetingDate DESC, id DESC`.
    - Tie-breaker: `, id DESC` automatically appended if `id` is omitted.
    - **Allowed sort keys (`MeetingSearchSpecification.ALLOWED_SORT_KEYS`):**
      `id`, `createdAt`, `updatedAt`, `meetingCode`, `meetingNumber`, `meetingDate`, `meetingTime`, `nextMeetingDate`, `nextPlanDate`, `meetingType`, `meetingStatus`, `meetingConducted`, `verificationStatus`, `verifiedAt`, `clientName`, `employeeName`, `assignedEmployeeName`.
12. **Error Responses:** `400` (invalid page/size/sort key/`fromDate > toDate`/validation), `401`, `403`.
13. **Data Scope & Authorization:** Only `status = ACTIVE` and `is_deleted = false` meetings for `targetEmployeeIds` (`effectiveSmIds` if `smOnly == true`, else `effectiveEmployeeIds`).
14. **Frontend Example:** See [Section 7.4](#74-prospect-conversion-and-meeting-drilldowns).

---

### 4.5 POST `/api/v1/meetings/dashboard/prospects`

1. **HTTP Method:** `POST`
2. **Exact URL:** `/api/v1/meetings/dashboard/prospects?page=0&size=20&sort=lastUpdatedDate,asc`
3. **Purpose:** Paginated prospect drill-down matching `totalLeads` (`bucket = "ALL"`), `pendingLeads` (`PENDING`), `overdueLeads` (`OVERDUE`), `last30DaysContactStatus` (`NOT_MET_30D`, `ONCE_MET_30D`, `TWICE_OR_MORE_MET_30D`), and `prospectsWithFourPlusMeetings` (`FOUR_PLUS_MEETINGS`) summary counts (`totalElements` parity guaranteed under matching scope/filters).
4. **Authentication:** Required (`Bearer` JWT).
5. **Authorized Roles / Authorities:**
   `@PreAuthorize("hasAuthority('MEETING_DASHBOARD_OWN') or hasAnyRole('SALES_MANAGER', 'SM_TL', 'SM_HEAD', 'ADMIN', 'SUPER_ADMIN')")`.
6. **Request Headers:** `Authorization: Bearer <token>`, `Content-Type: application/json`, `Accept: application/json`.
7. **Exact Request JSON (`ALL` Leads Drill-Down Example & `OVERDUE` Example):**

   **All Leads (`bucket = "ALL"`) — minimal team-scoped request:**
   ```json
   {
     "bucket": "ALL",
     "smOnly": true
   }
   ```
   *(Send pagination in URL query parameters, e.g. `POST /api/v1/meetings/dashboard/prospects?page=0&size=20`. Sending `page`, `size`, or `sort` inside the JSON body has NO effect.)*

   **Full filter payload example (`OVERDUE` bucket):**
   ```json
   {
     "bucket": "OVERDUE",
     "keyword": "",
     "meetingModes": ["PHYSICAL", "ONLINE", "PHONE"],
     "fromDate": null,
     "toDate": null,
     "smOnly": true,
     "smEmployeeId": null,
     "smEmployeeIds": [],
     "smTlEmployeeId": null,
     "smTlEmployeeIds": []
   }
   ```
8. **Request Fields (`ProspectDashboardDrilldownRequest`):**
   | Field | Type | Required | Default | Validation / Notes |
   |---|---|---|---|---|
   | `bucket` | `ProspectBucket` enum | Optional | `ALL` | One of: `ALL`, `PENDING`, `OVERDUE`, `TODAYS_TASK`, `FUTURE_7_DAYS`, `NOT_MET_30D`, `ONCE_MET_30D`, `TWICE_OR_MORE_MET_30D`, `FOUR_PLUS_MEETINGS`, `MIN_COMPLETED_MEETINGS`. Null defaults to `ALL`. |
   | `minCompletedMeetings` | `Integer` | Conditional | `null` | **Required (1–10)** when `bucket = MIN_COMPLETED_MEETINGS` (`@Min(1) @Max(10)`, HTTP `400` if omitted/out of range); ignored otherwise. |
   | `keyword` | `string` | Optional | `null` | `@Size(max = 100)`. Matches `lead_code`, `client_name`, `mobile_number`, `email`, assigned SM `employee_code`/`first_name`/`last_name`/full name. |
   | `fromDate` | `LocalDate` (`yyyy-MM-dd`) | Optional | `null` | **Applied only when `bucket = FOUR_PLUS_MEETINGS`**; ignored by other buckets. Validates `fromDate <= toDate` whenever both sent. |
   | `toDate` | `LocalDate` (`yyyy-MM-dd`) | Optional | `null` | **Applied only when `bucket = FOUR_PLUS_MEETINGS`**. |
   | `meetingModes` | `MeetingMode[]` | Optional | All 3 modes | `@Size(max = 10)`. Eligible modes `PHYSICAL`, `ONLINE`, `PHONE`. |
   | `smEmployeeId` | `Long` | Optional | `null` | Must be `> 0` and in authorized scope. |
   | `smEmployeeIds` | `Long[]` | Optional | `null` | `@Size(max = 50)`. Each ID `> 0` and in authorized scope. |
   | `smTlEmployeeId` | `Long` | Optional | `null` | Must be `> 0` and an authorized `SM_TL`. |
   | `smTlEmployeeIds` | `Long[]` | Optional | `null` | `@Size(max = 50)`. Each ID `> 0` and an authorized `SM_TL`. |
   | `smOnly` | `Boolean` | Optional | `true` | `true`/omitted queries `effectiveSmIds` (matches `teamMetrics`); set `false` to query `effectiveEmployeeIds` (includes caller TL/Head assigned prospects). |
9. **Exact Successful Response JSON (`200 OK` — `ALL` Bucket Paginated Response):**
   ```json
   {
     "success": true,
     "status": 200,
     "message": "Request processed successfully.",
     "timestamp": "2026-12-15 12:35:00",
     "data": {
       "content": [
         {
           "leadId": 504,
           "leadCode": "LD000504",
           "uniqueLeadId": "BA-LD-2026-00504",
           "clientName": "Rohan Sharma",
           "mobileNumber": "9876543210",
           "email": "rohan.sharma@example.com",
           "location": "Mumbai",
           "leadStatus": "WORK_IN_PROGRESS",
           "leadStage": "FOLLOW_UP",
           "priority": "HIGH",
           "assignedSalesPersonId": 101,
           "assignedEmployeeCode": "SM101",
           "assignedEmployeeName": "Aarav Mehta",
           "assignmentDate": "2026-11-10",
           "assignedAt": "2026-11-10 10:15:00",
           "lastUpdatedDate": "2026-11-28",
           "hasActiveMeetingTask": true,
           "lastVerifiedDate": "2026-11-28",
           "overdue": true,
           "completedMeetingsLast30Days": 1,
           "completedMeetingsCount": 2,
           "contactStatus30Days": "ONCE_MET",
           "lastMeetingDate": "2026-12-10",
           "lastRemarks": "Reviewed KYCs and confirmed follow-up",
           "nextFollowupDate": "2026-12-18",
           "dueDate": "2026-12-18",
           "activeMeetingId": 915,
           "activeMeetingCode": "BA-MTG-2026-000915",
           "activeMeetingTitle": "Portfolio Walkthrough",
           "activeMeetingNumber": 2,
           "activeMeetingStatus": "SCHEDULED",
           "createdAt": "2026-11-09 16:20:00"
         }
       ],
       "pageNumber": 0,
       "pageSize": 20,
       "totalElements": 45,
       "totalPages": 3,
       "first": true,
       "last": false,
       "hasNext": true,
       "hasPrevious": false,
       "empty": false,
       "sort": "lastUpdatedDate: ASC,id: DESC"
     }
   }
   ```
10. **Response Field Descriptions (`PageResponse<ProspectDashboardItemResponse>`):**
    - **Page wrapper (`data`):**
      - `content` (`ProspectDashboardItemResponse[]`): Array of eligible prospect records on the current page.
      - `pageNumber` (`int`): Zero-based current page index.
      - `pageSize` (`int`): Requested page size (`1..100`, default `20`).
      - `totalElements` (`long`): Exact total count across all pages matching the same filters/scope as `/summary.data.teamMetrics`.
      - `totalPages` (`int`), `first` (`boolean`), `last` (`boolean`), `hasNext` (`boolean`), `hasPrevious` (`boolean`), `empty` (`boolean`), `sort` (`string`, formatted Spring `Sort` string).
    - **Prospect item fields (`data.content[i]`):**
      - Lead identity: `leadId` (`Long`), `leadCode` (`string`), `uniqueLeadId` (`string`).
      - Lead name & contact: `clientName` (`string`), `mobileNumber` (`string`), `email` (`string | null`), `location` (`string | null`).
      - Status fields: `leadStatus` (`LeadStatus`), `leadStage` (`LeadStage`), `priority` (`LeadPriority`).
      - Assigned salesperson: `assignedSalesPersonId` (`Long | null`), `assignedEmployeeCode` (`string | null`), `assignedEmployeeName` (`string | null`).
      - Activity / aging: `assignmentDate` (`LocalDate | null`: `COALESCE(l.assignment_date, DATE(l.assigned_at))`), `assignedAt` (`LocalDateTime | null`), `lastUpdatedDate` (`LocalDate | null`), `hasActiveMeetingTask` (`boolean`: `true` if >= 1 active `SCHEDULED` or `RESCHEDULED` meeting), `lastVerifiedDate` (`LocalDate | null`: latest `DATE(verified_at)` on verified `COMPLETED`/`NOT_CONDUCTED` active meeting), `overdue` (`boolean`: `true` iff `lastUpdatedDate != null && lastUpdatedDate < today.minusDays(15)` IST).
      - Contact counts: `completedMeetingsLast30Days` (`long`), `completedMeetingsCount` (`long`: lifetime or within `[fromDate, toDate]` when `bucket = FOUR_PLUS_MEETINGS`), `contactStatus30Days` (`string`: `"NOT_MET"` | `"ONCE_MET"` | `"TWICE_OR_MORE_MET"`).
      - Active / last meeting & task enrichment (batched per page): `lastMeetingDate` (`LocalDate | null`), `lastRemarks` (`string | null`), `nextFollowupDate` (`LocalDate | null`), `dueDate` (`LocalDate | null`), `activeMeetingId` (`Long | null`), `activeMeetingCode` (`string | null`), `activeMeetingTitle` (`string | null`), `activeMeetingNumber` (`Integer | null`), `activeMeetingStatus` (`MeetingStatus | null`).
      - Audit: `createdAt` (`LocalDateTime | null`).
11. **Pagination & Sorting (`Pageable` Binding):**
    - **Binding mechanism:** **URL query-parameter-based** via Spring MVC `Pageable` (`?page=0&size=20&sort=lastUpdatedDate,asc`), validated by `MeetingSearchCriteriaHelper.validatePageBounds`. **NOT** request-body-based (`ProspectDashboardDrilldownRequest` contains no pagination/sort properties).
    - Query params: `page` (default `0`, must be `>= 0`), `size` (default `20`, must be `1..100`), `sort` (repeatable `property,asc|desc`).
    - Default sort when omitted: `lastUpdatedDate ASC, id DESC` (non-null oldest dates appear first and undated tasks with `lastUpdatedDate = null` appear last, ordered by SQL `(last_updated_date IS NULL) ASC, last_updated_date ASC, l.id DESC`).
    - Tie-breaker: `, id DESC` is automatically appended whenever `id` is omitted from custom `sort`.
    - **Allowed sort keys (`ALLOWED_PROSPECT_SORT_KEYS`):**
      `id`, `leadId`, `leadCode`, `clientName`, `leadStatus`, `leadStage`, `priority`, `assignedAt`, `assignmentDate`, `lastUpdatedDate`, `completedMeetingsLast30Days`, `completedMeetingsCount`, `createdAt`, `assignedEmployeeName`.
12. **Error Responses:** `400`, `401`, `403`.
13. **Data Scope & Authorization:** Same prospect eligibility predicates and `SalesHierarchyScopeResolver` scope as `/summary.data.teamMetrics`.
14. **Frontend Example:** See [Section 7.4](#74-prospect-conversion-and-meeting-drilldowns).

---

### 4.6 POST `/api/v1/meetings/dashboard/conversions`

1. **HTTP Method:** `POST`
2. **Exact URL:** `/api/v1/meetings/dashboard/conversions?page=0&size=20&sort=convertedAt,desc`
3. **Purpose:** Paginated **Clients Made** drill-down backed by immutable `leads.converted_at` and `leads.converted_sales_person_id`. Preserves original SM attribution even if the lead is later transferred or reassigned.
4. **Authentication:** Required (`Bearer` JWT).
5. **Authorized Roles / Authorities:**
   `@PreAuthorize("hasAuthority('MEETING_DASHBOARD_OWN') or hasAnyRole('SALES_MANAGER', 'SM_TL', 'SM_HEAD', 'ADMIN', 'SUPER_ADMIN')")`.
6. **Request Headers:** `Authorization: Bearer <token>`, `Content-Type: application/json`, `Accept: application/json`.
7. **Exact Request JSON:**
   ```json
   {
     "fromDate": "2026-12-01",
     "toDate": "2026-12-31",
     "keyword": "",
     "smOnly": true,
     "smEmployeeId": null,
     "smEmployeeIds": [],
     "smTlEmployeeId": null,
     "smTlEmployeeIds": []
   }
   ```
8. **Request Fields (`ConversionDashboardDrilldownRequest`):**
   | Field | Type | Required | Default | Validation / Notes |
   |---|---|---|---|---|
   | `keyword` | `string` | Optional | `null` | `@Size(max = 100)`. Matches `lead_code`, `client_name`, `mobile_number`, `email`, `convertedSalesPerson` (`cu.employee_code`, `cu.first_name`, `cu.last_name`, full name). |
   | `fromDate` | `LocalDate` (`yyyy-MM-dd`) | Optional | `null` | Inclusive IST start boundary: `converted_at >= fromDate 00:00:00`. Must be `<= toDate`. |
   | `toDate` | `LocalDate` (`yyyy-MM-dd`) | Optional | `null` | Inclusive IST date boundary: `converted_at < (toDate + 1 day) 00:00:00`. |
   | `smEmployeeId` | `Long` | Optional | `null` | Must be `> 0` and in authorized scope. Filters by `converted_sales_person_id`. |
   | `smEmployeeIds` | `Long[]` | Optional | `null` | `@Size(max = 50)`. |
   | `smTlEmployeeId` | `Long` | Optional | `null` | Must be `> 0` and authorized `SM_TL`. |
   | `smTlEmployeeIds` | `Long[]` | Optional | `null` | `@Size(max = 50)`. |
   | `smOnly` | `Boolean` | Optional | `true` | `true`/omitted queries `effectiveSmIds`; `false` queries `effectiveEmployeeIds`. |
9. **Exact Successful Response JSON (`200 OK`):**
   ```json
   {
     "success": true,
     "status": 200,
     "message": "Request processed successfully.",
     "timestamp": "2026-12-15 12:35:00",
     "data": {
       "content": [
         {
           "leadId": 412,
           "leadCode": "LD000412",
           "uniqueLeadId": "BA-LD-2026-00412",
           "clientName": "Neha Kapoor",
           "mobileNumber": "9811122233",
           "email": "neha.kapoor@example.com",
           "location": "Pune",
           "leadStatus": "CONVERTED",
           "leadStage": "CLIENT_ONBOARDED",
           "convertedAt": "2026-12-08 16:42:10",
           "convertedSalesPersonId": 101,
           "convertedEmployeeCode": "SM101",
           "convertedEmployeeName": "Aarav Mehta",
           "assignedSalesPersonId": 101,
           "assignedEmployeeCode": "SM101",
           "assignedEmployeeName": "Aarav Mehta",
           "clientId": 218,
           "clientCode": "CL000218",
           "lastRemarks": "Closed after 2nd follow-up",
           "completedMeetingsCount": 2
         }
       ],
       "pageNumber": 0,
       "pageSize": 20,
       "totalElements": 4,
       "totalPages": 1,
       "first": true,
       "last": true,
       "hasNext": false,
       "hasPrevious": false,
       "empty": false,
       "sort": "convertedAt: DESC,id: DESC"
     }
   }
   ```
10. **Response Field Descriptions (`ConversionDashboardItemResponse`):**
    - `leadId` (`long`), `leadCode` (`string`), `uniqueLeadId` (`string`), `clientName` (`string`), `mobileNumber` (`string`), `email` (`string | null`), `location` (`string | null`).
    - `leadStatus` (`LeadStatus`): Current status (usually `CONVERTED`; could be `TRANSFERRED` if later transferred — original conversion still counts).
    - `leadStage` (`LeadStage`).
    - `convertedAt` (`LocalDateTime`): First `Lead -> CONVERTED` timestamp in `Asia/Kolkata`.
    - `convertedSalesPersonId` (`long`), `convertedEmployeeCode` (`string`), `convertedEmployeeName` (`string | null`): Immutable SM attribution captured at conversion time.
    - `assignedSalesPersonId` (`long | null`), `assignedEmployeeCode` (`string | null`), `assignedEmployeeName` (`string | null`): Current assignee (may differ from `convertedSalesPerson*` if reassigned/transferred later).
    - `clientId` (`Long | null`), `clientCode` (`string | null`): Linked `clients` record (`lead_id = l.id` and `is_deleted = 0`), when present.
    - `lastRemarks` (`string | null`): Latest completed meeting remark falling back to lead `meeting_remarks` / `remarks`.
    - `completedMeetingsCount` (`long`): Lifetime completed conducted eligible-mode meetings on this lead.
11. **Pagination & Sorting (`Pageable` Binding):**
    - **Binding mechanism:** **URL query-parameter-based** via Spring MVC `Pageable` (`?page=0&size=20&sort=convertedAt,desc`), NOT request-body-based.
    - Query params: `page` (default `0`), `size` (default `20`, max `100`), `sort`.
    - Default sort when omitted: `convertedAt DESC, id DESC`.
    - **Allowed sort keys (`ALLOWED_CONVERSION_SORT_KEYS`):**
      `id`, `leadId`, `leadCode`, `clientName`, `convertedAt`, `convertedEmployeeName`.
12. **Error Responses:** `400`, `401`, `403`.
13. **Data Scope & Authorization:** Queries `leads l WHERE l.is_deleted = 0 AND l.converted_at IS NOT NULL AND l.converted_sales_person_id IN (:targetIds)`. Legacy `CONVERTED` rows created before V60 (`converted_at IS NULL`) and soft-deleted leads (`is_deleted = 1`) are excluded; historical timestamps are never fabricated.
14. **Frontend Example:** See [Section 7.4](#74-prospect-conversion-and-meeting-drilldowns).

---

### 4.7 POST `/api/v1/meetings/dashboard/pending-tasks`

1. **HTTP Method:** `POST`
2. **Exact URL:** `/api/v1/meetings/dashboard/pending-tasks?page=0&size=20&sort=dueDate,asc`
3. **Purpose:** Unified task-level drill-down returning exact 1:1 `totalElements` parity with `summary.data.teamMetrics.pendingTask` (`taskScope = "PENDING"`) and `summary.data.teamMetrics.todaysTask` (`taskScope = "TODAY"`).
4. **Authentication:** Required (`Bearer` JWT).
5. **Authorized Roles / Authorities:**
   `@PreAuthorize("hasAuthority('MEETING_DASHBOARD_OWN') or hasAnyRole('SALES_MANAGER', 'SM_TL', 'SM_HEAD', 'ADMIN', 'SUPER_ADMIN')")`.
6. **Request Headers:** `Authorization: Bearer <token>`, `Content-Type: application/json`, `Accept: application/json`.
7. **Exact Request JSON:**
   ```json
   {
     "taskScope": "TODAY",
     "taskType": null,
     "keyword": "",
     "meetingModes": ["PHYSICAL", "ONLINE", "PHONE"],
     "smOnly": true,
     "smEmployeeId": null,
     "smEmployeeIds": [],
     "smTlEmployeeId": null,
     "smTlEmployeeIds": []
   }
   ```
8. **Request Fields (`PendingTaskDrilldownRequest`):**
   | Field | Type | Required | Default | Validation / Notes |
   |---|---|---|---|---|
   | `taskScope` | `TaskScope` enum | Optional | `PENDING` | `PENDING` (matches `pendingTask`) or `TODAY` (matches `todaysTask`). |
   | `taskType` | `TaskType` enum | Optional | `null` | `null` returns unified list; `LEAD_TASK`, `FOLLOW_UP_MEETING`, or `MEETING_TASK`. |
   | `keyword` | `string` | Optional | `null` | `@Size(max = 100)`. Matches `lead_code`, `client_name`, `mobile_number`, `email`, assigned SM `employee_code`/`first_name`/`last_name`/full name. |
   | `meetingModes` | `MeetingMode[]` | Optional | All 3 modes | `@Size(max = 10)`. Eligible modes `PHYSICAL`, `ONLINE`, `PHONE`. |
   | `smEmployeeId` | `Long` | Optional | `null` | Must be `> 0` and in authorized scope. |
   | `smEmployeeIds` | `Long[]` | Optional | `null` | `@Size(max = 50)`. |
   | `smTlEmployeeId` | `Long` | Optional | `null` | Must be `> 0` and authorized `SM_TL`. |
   | `smTlEmployeeIds` | `Long[]` | Optional | `null` | `@Size(max = 50)`. |
   | `smOnly` | `Boolean` | Optional | `true` | `true`/omitted queries `effectiveSmIds`; `false` queries `effectiveEmployeeIds`. |
9. **Exact Successful Response JSON (`200 OK`):**
   ```json
   {
     "success": true,
     "status": 200,
     "message": "Request processed successfully.",
     "timestamp": "2026-12-15 12:35:00",
     "data": {
       "content": [
         {
           "taskType": "FOLLOW_UP_MEETING",
           "leadId": 504,
           "leadCode": "LD000504",
           "uniqueLeadId": "BA-LD-2026-00504",
           "clientName": "Rohan Sharma",
           "mobileNumber": "9876543210",
           "email": "rohan.sharma@example.com",
           "location": "Mumbai",
           "leadStatus": "MEETING_SCHEDULED",
           "leadStage": "FOLLOW_UP",
           "priority": "HIGH",
           "assignedSalesPersonId": 101,
           "assignedEmployeeCode": "SM101",
           "assignedEmployeeName": "Aarav Mehta",
           "meetingId": 915,
           "meetingCode": "BA-MTG-2026-000915",
           "meetingTitle": "KYC Review Call",
           "meetingNumber": 2,
           "meetingType": "FOLLOW_UP",
           "meetingMode": "ONLINE",
           "meetingStatus": "SCHEDULED",
           "meetingDate": "2026-12-15",
           "meetingTime": "10:00:00",
           "dueDate": "2026-12-15",
           "nextFollowupDate": "2026-12-22",
           "lastMeetingDate": "2026-12-10",
           "lastRemarks": "Scheduled for today",
           "assignmentDate": "2026-12-05",
           "assignedAt": "2026-12-05 10:00:00",
           "lastUpdatedDate": "2026-12-10",
           "completedMeetingsCount": 1
         }
       ],
       "pageNumber": 0,
       "pageSize": 20,
       "totalElements": 8,
       "totalPages": 1,
       "first": true,
       "last": true,
       "hasNext": false,
       "hasPrevious": false,
       "empty": false,
       "sort": "dueDate: ASC,lastUpdatedDate: ASC,id: DESC"
     }
   }
   ```
10. **Pagination & Sorting (`Pageable` Binding):**
    - URL query params `page` (default `0`), `size` (`1..100`, default `20`), `sort`.
    - Default sort: `(dueDate IS NULL) ASC, dueDate ASC, (lastUpdatedDate IS NULL) ASC, lastUpdatedDate ASC, lead_id DESC, COALESCE(meeting_id, 0) DESC`.
    - **Allowed sort keys (`ALLOWED_PENDING_TASK_SORT_KEYS`):**
      `id`, `leadId`, `taskType`, `leadCode`, `clientName`, `dueDate`, `lastUpdatedDate`, `meetingDate`, `assignedEmployeeName`.
11. **Error Responses:** `400`, `401`, `403`.

---

### 4.8 POST `/api/v1/meetings/dashboard/weekly-meetings/prospects`

1. **HTTP Method:** `POST`
2. **Exact URL:** `/api/v1/meetings/dashboard/weekly-meetings/prospects?page=0&size=20&sort=meetingDate,desc`
3. **Purpose:** Unique-prospect paginated drill-down matching `weeklyConductedProspectTrend` weekly buckets. Even if a prospect had multiple completed meetings in the week across one or more team SMs, the prospect appears **once** (`ROW_NUMBER() OVER (PARTITION BY m.lead_id ORDER BY m.meeting_date DESC, m.id DESC) = 1`) with its latest representative meeting metadata and `weekMeetingsCount`.
4. **Authentication:** Required (`Bearer` JWT).
5. **Authorized Roles / Authorities:**
   `@PreAuthorize("hasAuthority('MEETING_DASHBOARD_OWN') or hasAnyRole('SALES_MANAGER', 'SM_TL', 'SM_HEAD', 'ADMIN', 'SUPER_ADMIN')")`.
6. **Request Headers:** `Authorization: Bearer <token>`, `Content-Type: application/json`, `Accept: application/json`.
7. **Exact Request JSON:**
   ```json
   {
     "weekStart": "2026-12-07",
     "fromDate": null,
     "toDate": null,
     "keyword": "",
     "meetingModes": ["PHYSICAL", "ONLINE", "PHONE"],
     "smOnly": true,
     "smEmployeeId": null,
     "smEmployeeIds": [],
     "smTlEmployeeId": null,
     "smTlEmployeeIds": []
   }
   ```
8. **Request Fields (`WeeklyMeetingProspectDrilldownRequest`):**
   | Field | Type | Required | Default | Validation / Notes |
   |---|---|---|---|---|
   | `weekStart` | `LocalDate` (`yyyy-MM-dd`) | Optional | Current IST Monday | Used when `fromDate`/`toDate` are omitted (`from = weekStart`, `to = endOfWeekSunday(weekStart)` capped at `today` when in current week). |
   | `fromDate` | `LocalDate` (`yyyy-MM-dd`) | Optional | Derived | Explicit range start override; must be `<= toDate`. |
   | `toDate` | `LocalDate` (`yyyy-MM-dd`) | Optional | Derived | Explicit range end override (matches `WeeklyTrendPoint.weekEnd`). |
   | `keyword` | `string` | Optional | `null` | `@Size(max = 100)`. Matches `meeting_code`, `client_name`, `lead_code`, `mobile_number`, assigned SM `employee_code`/`first_name`/`last_name`/full name. |
   | `meetingModes` | `MeetingMode[]` | Optional | All 3 modes | `@Size(max = 10)`. |
   | `smEmployeeId` / `Ids` / `smTlEmployeeId` / `Ids` / `smOnly` | — | Optional | `smOnly = true` | Validated by `SalesHierarchyScopeResolver`. |
9. **Exact Successful Response JSON (`200 OK`):**
   ```json
   {
     "success": true,
     "status": 200,
     "message": "Request processed successfully.",
     "timestamp": "2026-12-15 12:35:00",
     "data": {
       "content": [
         {
           "leadId": 504,
           "leadCode": "LD000504",
           "uniqueLeadId": "BA-LD-2026-00504",
           "clientName": "Rohan Sharma",
           "mobileNumber": "9876543210",
           "email": "rohan.sharma@example.com",
           "location": "Mumbai",
           "leadStatus": "WORK_IN_PROGRESS",
           "leadStage": "FOLLOW_UP",
           "priority": "HIGH",
           "assignedSalesPersonId": 101,
           "assignedEmployeeCode": "SM101",
           "assignedEmployeeName": "Aarav Mehta",
           "meetingId": 918,
           "meetingCode": "BA-MTG-2026-000918",
           "meetingTitle": "Portfolio Review",
           "meetingNumber": 3,
           "meetingType": "FOLLOW_UP",
           "meetingMode": "ONLINE",
           "meetingStatus": "COMPLETED",
           "meetingDate": "2026-12-11",
           "meetingTime": "10:00:00",
           "nextFollowupDate": "2026-12-18",
           "lastRemarks": "Agreed to finalise allocation",
           "weekMeetingsCount": 2,
           "completedMeetingsCount": 5
         }
       ],
       "pageNumber": 0,
       "pageSize": 20,
       "totalElements": 12,
       "totalPages": 1,
       "first": true,
       "last": true,
       "hasNext": false,
       "hasPrevious": false,
       "empty": false,
       "sort": "meetingDate: DESC,id: DESC"
     }
   }
   ```
10. **Pagination & Sorting (`Pageable` Binding):**
    - URL query params `page` (default `0`), `size` (`1..100`, default `20`), `sort`.
    - Default sort: `meetingDate DESC, meetingId DESC, leadId DESC`.
    - **Allowed sort keys (`ALLOWED_WEEKLY_MEETING_SORT_KEYS`):**
      `id`, `leadId`, `meetingDate`, `leadCode`, `clientName`, `weekMeetingsCount`, `assignedEmployeeName`.
11. **Error Responses:** `400`, `401`, `403`.

---

## 5. Dashboard Metrics, Business Rules & `pendingTask` Contract

All calendar calculations use `Asia/Kolkata` (`DateTimeUtil`).

### 5.1 Eligible Prospect Population (Shared Across Leads, Pending, Overdue, 30-Day Contact, 4+ Meetings, and `/prospects`)
A row in `leads l` qualifies iff ALL of the following hold:
1. `l.assigned_sales_person_id IN (:targetSmIds)`
2. `l.is_deleted = 0` (`false`)
3. `l.lead_status NOT IN ('CONVERTED', 'ALREADY_CLIENT', 'REMOVED', 'NOT_INTERESTED', 'LOST', 'DUPLICATE')` (`SalesDashboardCriteria.EXCLUDED_PROSPECT_STATUSES`)
4. `l.duplicate_lead_status <> 'DUPLICATE'`
5. `NOT (l.lead_status = 'TRANSFERRED' AND l.converted_at IS NOT NULL)` (leads converted first and later transferred are historical conversions, not active prospects)

Every lead-level KPI counts `DISTINCT l.id`; historical meetings never multiply lead counts.

### 5.2 Pending vs Overdue & `Last Updated` Rule
- **Assignment date (`ASSIGNMENT_DATE_EXPR`):** `COALESCE(l.assignment_date, DATE(l.assigned_at))`
- **Active meeting task (`has_active_task`):** `1` if the lead has at least one active non-deleted meeting (`m.is_deleted = 0 AND m.status = 'ACTIVE'`) with `m.meeting_status IN ('SCHEDULED', 'RESCHEDULED')`. Historical meetings alone never set `has_active_task = 1`.
- **Last verified date (`last_verified_date`):** `MAX(DATE(mv.verified_at))` across active non-deleted meetings on that lead where `m.meeting_status IN ('COMPLETED', 'NOT_CONDUCTED')`, `mv.is_deleted = 0`, `mv.verification_status = 'VERIFIED'`, and `mv.verified_at IS NOT NULL`. *(A verified `NOT_CONDUCTED` meeting contributes activity timestamp here without counting as a completed meeting or active task.)*
- **`Last Updated` (`LAST_UPDATED_EXPR`):**
  - If `has_active_task = 1`: `COALESCE(last_verified_date, assignment_date)`
  - Else (no active scheduled/rescheduled meeting): `assignment_date`
- **15-Day Overdue Threshold:** `cutoffDate = today.minusDays(15)` (IST):
  - **Overdue Leads:** `lastUpdatedDate IS NOT NULL AND lastUpdatedDate < cutoffDate` (16+ days old). Exactly 15 days old (`lastUpdatedDate == cutoffDate`) is **NOT** overdue.
  - **Pending Leads:** `lastUpdatedDate IS NULL OR lastUpdatedDate >= cutoffDate` (0–15 days old, or undated lead tasks).
  - **Mutually exclusive & exhaustive:** `pendingLeads + overdueLeads == totalLeads`.

### 5.3 Metric-by-Metric Reference Table

| Metric | Exact Definition & Date Boundaries (`Asia/Kolkata`) |
|---|---|
| **Total Members** (`totalMembers`) | Count of distinct active eligible `SALES_MANAGER` users in `scope.effectiveSms()`. Excludes caller `SM_TL`/`SM_HEAD` and non-SM roles (`RM`/`SC`/`PC`). Always `1` in `ownDashboardMetrics`. |
| **Total Leads** (`totalLeads`) | Count of distinct eligible prospects (`bucket = ALL`) assigned to scoped SM(s). |
| **Pending Leads** (`pendingLeads`) | Eligible prospects where `lastUpdatedDate IS NULL OR lastUpdatedDate >= today - 15d` (`bucket = PENDING`). |
| **Overdue Leads** (`overdueLeads`) | Eligible prospects where `lastUpdatedDate IS NOT NULL AND lastUpdatedDate < today - 15d` (`bucket = OVERDUE`). |
| **Completed Meeting Eligibility** (used by all Meeting Period & Trend cards, 30-Day Status, 4+ Meetings) | Meetings table `m` with `m.is_deleted = 0`, `m.status = 'ACTIVE'`, `m.meeting_status = 'COMPLETED'`, `m.meeting_conducted = 'CONDUCTED'`, `m.meeting_mode IN ('PHYSICAL', 'ONLINE', 'PHONE')` (further intersected if `meetingModes` filter supplied). **Excludes** `SCHEDULED`, `RESCHEDULED`, `CANCELLED`, `NO_SHOW`, `NOT_CONDUCTED`. Does **not** require Process Coordinator verification (`verification_status`), preserving existing SM `completedMeetings` parity. |
| **Meetings Done Today** (`meetings.today`) | Completed eligible meetings with `m.meeting_date = today` (IST). |
| **Meetings Done This Week** (`meetings.thisWeek`) | Completed eligible meetings with `m.meeting_date BETWEEN weekStart AND weekEnd`, where `weekStart = Monday` and `weekEnd = Sunday` of the current IST week (`TemporalAdjusters.previousOrSame(MONDAY)` to `nextOrSame(SUNDAY)`). |
| **Meetings Done This Month** (`meetings.thisMonth`) | Completed eligible meetings within current IST calendar month `[1st of month, last day of month]`. |
| **Meetings Done Last Month** (`meetings.lastMonth`) | Completed eligible meetings within previous IST calendar month `[1st of prev month, last day of prev month]`. |
| **Meeting Trends** (`meetings.monthlyTrend`) | Always returns **4 chronological buckets**: `[currentMonth - 3, currentMonth - 2, currentMonth - 1, currentMonth]`. Each item has `month` (`yyyy-MM`), `label` (`MMM yyyy`, e.g. `"Dec 2026"`), `count` (`0` if none). |
| **Clients Made Attribution** (all Conversion metrics & `/conversions`) | Anchored on first `Lead -> CONVERTED` transition via `LeadConversionHelper.markConvertedIfFirstTransition`: `l.is_deleted = 0 AND l.converted_at IS NOT NULL AND l.converted_sales_person_id IN (:scopedIds)`. Subsequent transfers (`TRANSFERRED`), edits, or `assigned_sales_person_id` changes preserve the original `converted_at` and `converted_sales_person_id`. |
| **Clients Made This Week** (`conversions.thisWeek`) | Conversions with `l.converted_at >= Monday 00:00:00` and `< (Sunday + 1 day) 00:00:00`. |
| **Clients Made This Month** (`conversions.thisMonth`) | Conversions within `[1st of current month 00:00:00, 1st of next month 00:00:00)`. |
| **Clients Made Last Month** (`conversions.lastMonth`) | Conversions within `[1st of previous month 00:00:00, 1st of current month 00:00:00)`. |
| **Client Trends** (`conversions.monthlyTrend`) | Always returns **4 chronological buckets** (`[currentMonth - 3 .. currentMonth]`) using `[monthStart 00:00:00, nextMonthStart 00:00:00)`. Zero-count months included with `count: 0`. |
| **Not Met** (`last30DaysContactStatus.notMet`) | Eligible prospects having **0** completed eligible meetings with `m.meeting_date BETWEEN (today - 29 days) AND today` (`bucket = NOT_MET_30D`). |
| **Once Met** (`last30DaysContactStatus.onceMet`) | Eligible prospects having **exactly 1** completed eligible meeting in the rolling 30-day window (`today - 29 days .. today`) (`bucket = ONCE_MET_30D`). |
| **Twice or More Met** (`last30DaysContactStatus.twiceOrMoreMet`) | Eligible prospects having **>= 2** completed eligible meetings in `[today - 29 days .. today]` (`bucket = TWICE_OR_MORE_MET_30D`). `notMet + onceMet + twiceOrMoreMet == totalLeads`. |
| **Prospects with 4+ Completed Meetings** (`prospectsWithFourPlusMeetings`) | Eligible prospects with **>= 4 actual completed eligible meeting records** (counted per record, not inferred from `meeting_number`). Uses **lifetime count** unless `fromDate` / `toDate` are passed (`m.meeting_date >= fromDate` / `<= toDate`) (`bucket = FOUR_PLUS_MEETINGS`). |

### 5.4 Backend-Owned `pendingTask` Contract & Deduplication Rules

The backend exposes a first-class, deduplicated **`pendingTask`** field across the dashboard aggregate responses:

- **Response JSON Paths:**
  - Team / Authorized Hierarchy Combined: `POST /api/v1/meetings/dashboard/summary` -> **`data.teamMetrics.pendingTask`**
  - Caller Own: `POST /api/v1/meetings/dashboard/summary` -> **`data.ownDashboardMetrics.pendingTask`**
  - Individual SM: `POST /api/v1/meetings/dashboard/member-performance` -> **`data[i].pendingTask`** (and `team-performance` -> **`data[i].members[j].pendingTask`**)
  - Per-TL Team Rollup: `POST /api/v1/meetings/dashboard/team-performance` -> **`data[i].pendingTask`**

- **Exact Mathematical Definition:**
  `pendingTask` combines two non-overlapping sets across eligible prospects (`l.assigned_sales_person_id IN (:targetIds)`):
  1. **Eligible pending actionable leads without an active scheduled follow-up task:** Eligible prospects that are non-overdue (`lastUpdatedDate IS NULL OR lastUpdatedDate >= today - 15 days`) and have `0` active eligible scheduled/rescheduled `FOLLOW_UP` meetings.
  2. **Eligible scheduled `FOLLOW_UP` meeting tasks whose parent lead is eligible and not overdue:** Active meetings (`m.is_deleted = 0 AND m.status = 'ACTIVE'`, `m.meeting_type = 'FOLLOW_UP'`, `m.meeting_status IN ('SCHEDULED', 'RESCHEDULED')`, `m.meeting_mode IN (:eligibleModes)`) attached to eligible non-overdue parent prospects.

- **Deduplication & Task-Level Semantics:**
  - A pending lead **with 0 scheduled `FOLLOW_UP` meetings** (including a lead with only an active `INTRO` meeting or historical meetings) contributes **`1`**.
  - A pending lead **with 1 active scheduled/rescheduled `FOLLOW_UP` meeting** contributes **`1`** total (counted once via its scheduled follow-up task, not `2`).
  - A pending lead **with `N >= 1` active scheduled/rescheduled `FOLLOW_UP` meetings** contributes **`N`** (task-level count of active scheduled `FOLLOW_UP` tasks; the parent lead adds `0` additional count).
  - Overdue leads (`lastUpdatedDate < today - 15 days`), deleted/removed leads, excluded prospect statuses (`CONVERTED`, `ALREADY_CLIENT`, `REMOVED`, `NOT_INTERESTED`, `LOST`, `DUPLICATE`, `duplicate_lead_status = DUPLICATE`, or `TRANSFERRED` after conversion), deleted/inactive meetings, completed/cancelled/no-show/not-conducted meetings, and any scheduled `FOLLOW_UP` meeting whose parent lead is overdue or ineligible all contribute **`0`**.
  - Existing `pendingLeads` and legacy `scheduledMeetings` fields retain their exact prior semantics unchanged.

- **Role-Wise Scope Behavior (`SalesHierarchyScopeResolver`):**
  - **`SALES_MANAGER` (`SM`):** `teamMetrics.pendingTask` and `ownDashboardMetrics.pendingTask` both equal the SM's own `pendingTask` count.
  - **`SM_TL`:** `teamMetrics.pendingTask` aggregates strictly active direct-report `SALES_MANAGER`s (excludes caller TL and RM/SC/PC); `ownDashboardMetrics.pendingTask` holds the caller TL's own `pendingTask` count separately.
  - **`SM_HEAD`:** `teamMetrics.pendingTask` aggregates strictly active descendant `SALES_MANAGER`s across authorized `SM_TL` teams (excludes caller Head and TLs); `ownDashboardMetrics.pendingTask` holds the caller Head's own `pendingTask` count separately.
  - **`ADMIN` / `SUPER_ADMIN`:** `teamMetrics.pendingTask` aggregates across all active `SALES_MANAGER`s (filterable by `smTlEmployeeId`/`smEmployeeId`); cross-hierarchy filters for lower roles return HTTP `403`.

### 5.5 SM-TL Dashboard Enhancements (Today's Task, Future 7 Days, Weekly Trends, Cumulative 1st–10th)

1. **`todaysTask` (Today's Task — IST):**
   - For eligible non-overdue prospects (`lastUpdatedDate IS NULL OR lastUpdatedDate >= today - 15 days`):
     - If active scheduled/rescheduled eligible-mode meetings with `m.meeting_date = today` exist, counts those scheduled meetings due today (`mt.today_active_meeting_count`).
     - Otherwise, if the lead has no active scheduled/rescheduled meeting (`mt.has_active_task = 0`) and `COALESCE(DATE(l.next_plan_date), COALESCE(l.assignment_date, DATE(l.assigned_at))) = today`, contributes `1`.
   - Overdue parent prospects, future scheduled meetings, and completed meetings do not contribute to `todaysTask`.
   - Matches `POST /api/v1/meetings/dashboard/pending-tasks` (`taskScope = TODAY`) 1:1.

2. **`future7DaysTask` (Future 7 Days Task — Unmet Last Week):**
   - Counts current eligible team prospects having `0` `COMPLETED + CONDUCTED` eligible-mode meetings during the **previous IST Monday–Sunday calendar week** (`SalesDashboardDateUtil.previousWeekMonday(today)` .. `previousWeekSunday(today)`).
   - Matches `POST /api/v1/meetings/dashboard/prospects` (`bucket = FUTURE_7_DAYS`) 1:1.

3. **`weeklyConversionTrend` (Client Created Trend — Weekly from `2026-11-01` IST):**
   - Chronological weekly buckets anchored at `SalesDashboardCriteria.WEEKLY_TREND_START_DATE` (`2026-11-01`, Sunday -> partial Week 1 `2026-11-01..2026-11-01`, then `Mon..Sun`, current week capped at `today`). Returns empty list when `today < 2026-11-01`.
   - Uses immutable `l.converted_at` + `l.converted_sales_person_id` (preserving original SM attribution after transfers).
   - Drill-down: `POST /api/v1/meetings/dashboard/conversions` with `{ fromDate: weekStart, toDate: weekEnd }`.

4. **`weeklyConductedProspectTrend` (Meeting Conducted Trend — Weekly from `2026-11-01` IST):**
   - Same chronological week windows starting `2026-11-01` IST, counting **unique prospects met per week** (`COUNT(DISTINCT m.lead_id)`) over historical `m.assigned_employee_id IN (:scopedIds)` (`COMPLETED + CONDUCTED`, eligible modes, `l.is_deleted = 0`). Team rollups execute directly across `scope.effectiveSmIds()` so a prospect met by two team SMs in the same week is counted once.
   - Drill-down: `POST /api/v1/meetings/dashboard/weekly-meetings/prospects` with `{ weekStart }` (or `{ fromDate: weekStart, toDate: weekEnd }`).

5. **`cumulativeProspectMeetings` (1st to 10th Cumulative Prospect Meeting Graph):**
   - Ten cumulative threshold buckets (`threshold = 1..10`, `label = "1st".."10th"`) counting current eligible prospects with `>= threshold` lifetime `COMPLETED + CONDUCTED` eligible-mode meetings. A prospect with 5 meetings contributes to `1st`–`5th`; a prospect with > 10 contributes to all 10 thresholds.
   - Drill-down: `POST /api/v1/meetings/dashboard/prospects` with `{ bucket: "MIN_COMPLETED_MEETINGS", minCompletedMeetings: <1..10> }`.

> **Pending Product Confirmations (Documented Defaults Preserved Until Explicitly Changed):**
> 1. **Today's Task unscheduled due date:** Implemented as `COALESCE(DATE(l.next_plan_date), COALESCE(l.assignment_date, DATE(l.assigned_at))) = today` when `has_active_task = 0`. Awaiting SM UI code confirmation if `last_call_date` or another column is used.
> 2. **Future 7 Days Task:** Excludes prospects based on `COMPLETED + CONDUCTED` eligible-mode meetings during the previous calendar week (so `NOT_CONDUCTED` / `CANCELLED` rows keep the prospect in `future7DaysTask`). Awaiting confirmation if `OVERDUE` prospects or non-conducted meetings should be treated differently.
> 3. **Cumulative `1st`–`10th` "outside-active" scope:** Preserves active eligible prospect filters (`EXCLUDED_PROSPECT_STATUSES`, non-deleted, active team SMs). Historical converted/removed prospects are excluded from cumulative prospect bars unless product specifies otherwise.
> 4. **Staging `347 vs 79` PC UI verification:** Direct MySQL `blueant_crm` access and Process Coordinator UI source were not touched; exact staging payload audit remains separate.

---

## 6. Enum Reference

- **`ProspectBucket`**: `ALL`, `PENDING`, `OVERDUE`, `TODAYS_TASK`, `FUTURE_7_DAYS`, `NOT_MET_30D`, `ONCE_MET_30D`, `TWICE_OR_MORE_MET_30D`, `FOUR_PLUS_MEETINGS`, `MIN_COMPLETED_MEETINGS`
- **`TaskScope`** (`/pending-tasks`): `PENDING`, `TODAY`
- **`TaskType`** (`/pending-tasks`): `LEAD_TASK`, `FOLLOW_UP_MEETING`, `MEETING_TASK`
- **`MeetingMode`**: `PHYSICAL`, `ONLINE`, `PHONE` (all 3 are eligible)
- **`MeetingStatus`**: `SCHEDULED`, `COMPLETED`, `RESCHEDULED`, `CANCELLED`, `NO_SHOW`, `NOT_CONDUCTED`
- **`MeetingConductStatus`**: `CONDUCTED`, `NOT_CONDUCTED`
- **`MeetingType`**: `INTRO`, `FOLLOW_UP`
- **`VerificationStatus`**: `PENDING`, `VERIFIED`, `REJECTED`, `CLARIFICATION`
- **`SalesRole`**: `SM`, `RM`, `SC`, `OTHER`
- **`LeadStatus`**: `NEW`, `ASSIGNED`, `CONTACTED`, `MEETING_SCHEDULED`, `MEETING_COMPLETED`, `FOLLOW_UP_PENDING`, `WORK_IN_PROGRESS`, `DOCUMENT_PENDING`, `CONVERTED`, `ALREADY_CLIENT`, `NOT_INTERESTED`, `DUPLICATE`, `TRANSFERRED`, `ON_HOLD`, `LOST`, `REMOVED`
- **`LeadStage`**: `LEAD_CREATED`, `LEAD_ASSIGNED`, `DUPLICATE_CHECK`, `FIRST_CONTACT`, `INTRO_MEETING`, `INTRO_MEETING_SCHEDULED`, `INTRO_MEETING_COMPLETED`, `FOLLOW_UP`, `NEED_ANALYSIS`, `PRODUCT_DISCUSSION`, `PROPOSAL_SHARED`, `DOCUMENT_COLLECTION`, `INVESTMENT_CONFIRMED`, `SERVICE_REQUEST_CREATED`, `CRM_HANDOVER`, `PC_VERIFICATION`, `CLIENT_ONBOARDED`, `COMPLETED`
- **`LeadPriority`**: `LOW`, `MEDIUM`, `HIGH`, `CRITICAL`, `VIP`

---

## 7. Frontend Integration Guide

### 7.1 Parallel vs Dependent API Calls

Because scope and caller identity are resolved on the backend from the JWT token, the frontend **does not** need to wait for `/summary` before loading performance tables:

- **Execute in parallel on initial TL / Head / SM dashboard load:**
  - `POST /api/v1/meetings/dashboard/summary`
  - `POST /api/v1/meetings/dashboard/member-performance`
  - *(Conditional on role known from login/JWT)* `POST /api/v1/meetings/dashboard/team-performance` — **call only when caller is `SM_TL`, `SM_HEAD`, `ADMIN`, or `SUPER_ADMIN`**, never when caller role is `SALES_MANAGER` (otherwise it returns `403`).
- **Or (if role is unknown before initial render):** Call `/summary` first -> inspect `data.callerRoleCode` -> only fetch `/team-performance` if `callerRoleCode !== 'SALES_MANAGER'`.
- **Execute on user drill-down (card click / tab / pagination / search):**
  - Prospect cards (`Total`, `Pending`, `Overdue`, `Future 7 Days`, `Not Met`, `Once Met`, `Twice/More`, `4+ Meetings`, `1st–10th Bars`) -> `POST /api/v1/meetings/dashboard/prospects?page=0&size=20`
  - Task cards (`Pending Task`, `Today's Task`) -> `POST /api/v1/meetings/dashboard/pending-tasks?page=0&size=20`
  - Conversion cards (`This Week`, `This Month`, `Last Month`, Monthly/Weekly Trend bar click) -> `POST /api/v1/meetings/dashboard/conversions?page=0&size=20`
  - Meeting period/monthly cards (`Today`, `This Week`, `This Month`, `Last Month`, Monthly Trend bar click) -> `POST /api/v1/meetings/dashboard/meetings?page=0&size=20` with `smOnly: true`, `meetingStatuses: ["COMPLETED"]`, `meetingConducted: ["CONDUCTED"]`
  - Weekly Meeting Conducted Trend bar click -> `POST /api/v1/meetings/dashboard/weekly-meetings/prospects?page=0&size=20`

> **Filter-to-Drilldown Parity:** Whenever the user applies a global `keyword`, `meetingModes`, `smEmployeeId`/`smEmployeeIds`, or `smTlEmployeeId`/`smTlEmployeeIds` filter on `/summary`, pass those **exact same filters** into the drill-down `POST` body so `totalElements` matches the displayed card count.

### 7.2 Shared API Client & Initial Dashboard Load (TypeScript)

```ts
const API_BASE = import.meta.env.VITE_API_BASE_URL ?? "http://localhost:8080/api";

export class DashboardApiError extends Error {
  constructor(
    public readonly status: number,
    message: string,
    public readonly errorCode?: string,
    public readonly fieldErrors?: Record<string, string>
  ) {
    super(message);
  }
}

export async function postDashboard<T>(
  path: string,
  token: string,
  body: Record<string, unknown> = {},
  queryParams?: URLSearchParams
): Promise<T> {
  const qs = queryParams?.toString();
  const url = `${API_BASE}/v1/meetings/dashboard${path}${qs ? `?${qs}` : ""}`;

  const res = await fetch(url, {
    method: "POST",
    headers: {
      Authorization: `Bearer ${token}`,
      "Content-Type": "application/json",
      Accept: "application/json",
    },
    body: JSON.stringify(body ?? {}),
  });

  const payload = await res.json().catch(() => null);
  if (!res.ok) {
    // Handles 400 ApiError, 400 validation map, 401, 403
    throw new DashboardApiError(
      res.status,
      payload?.message ?? `Request failed with HTTP ${res.status}`,
      payload?.errorCode,
      payload?.errors
    );
  }
  return payload.data as T;
}

// Initial load (parallel when callerRole is already known from auth state)
export async function loadSalesDashboard(
  token: string,
  callerRoleCode: string,
  filters: {
    keyword?: string;
    meetingModes?: ("PHYSICAL" | "ONLINE" | "PHONE")[];
    smEmployeeIds?: number[];
    smTlEmployeeIds?: number[];
    fromDate?: string; // yyyy-MM-dd (affects 4+ meetings & legacy counts)
    toDate?: string;
  } = {}
) {
  const summaryPromise = postDashboard<any>("/summary", token, filters);
  const membersPromise = postDashboard<any[]>("/member-performance", token, filters);
  const teamPromise =
    callerRoleCode !== "SALES_MANAGER"
      ? postDashboard<any[]>("/team-performance", token, filters)
      : Promise.resolve([]);

  const [summary, members, teams] = await Promise.all([
    summaryPromise,
    membersPromise,
    teamPromise,
  ]);
  return { summary, members, teams };
}
```

### 7.3 Member and Team Performance

```ts
// Fetch SMs filtered to a specific SM_TL (e.g., SM_HEAD selecting one TL tab)
export async function loadTeamAndMembersForTl(
  token: string,
  smTlEmployeeId: number,
  keyword = ""
) {
  const body = { smTlEmployeeId, keyword };
  const [teams, members] = await Promise.all([
    postDashboard<any[]>("/team-performance", token, body),
    postDashboard<any[]>("/member-performance", token, body),
  ]);
  return { team: teams[0] ?? null, members };
}
```

### 7.4 Prospect, Conversion, and Meeting Drilldowns

```ts
export type ProspectBucket =
  | "ALL"
  | "PENDING"
  | "OVERDUE"
  | "TODAYS_TASK"
  | "FUTURE_7_DAYS"
  | "NOT_MET_30D"
  | "ONCE_MET_30D"
  | "TWICE_OR_MORE_MET_30D"
  | "FOUR_PLUS_MEETINGS"
  | "MIN_COMPLETED_MEETINGS";

// 1. Prospect Drilldown (cards: Total, Pending, Overdue, Future 7 Days, Not Met, Once Met, Twice+, 4+, 1st-10th Bars)
export function fetchProspectDrilldown(
  token: string,
  params: {
    bucket: ProspectBucket;
    minCompletedMeetings?: number; // required 1..10 for MIN_COMPLETED_MEETINGS
    page?: number;
    size?: number;
    sort?: string; // e.g. "lastUpdatedDate,asc"
    keyword?: string;
    meetingModes?: ("PHYSICAL" | "ONLINE" | "PHONE")[];
    fromDate?: string; // used only for FOUR_PLUS_MEETINGS
    toDate?: string;
    smEmployeeId?: number;
    smTlEmployeeId?: number;
    smOnly?: boolean; // default true
  }
) {
  const query = new URLSearchParams({
    page: String(params.page ?? 0),
    size: String(params.size ?? 20),
  });
  if (params.sort) query.set("sort", params.sort);

  const { page, size, sort, ...body } = params;
  return postDashboard<any>("/prospects", token, { smOnly: true, ...body }, query);
}

// 2. Conversion Drilldown (cards: Clients Made This Week / This Month / Last Month / Trend)
export function fetchConversionDrilldown(
  token: string,
  params: {
    fromDate?: string; // yyyy-MM-dd (IST)
    toDate?: string;   // yyyy-MM-dd (IST)
    page?: number;
    size?: number;
    sort?: string;     // default "convertedAt,desc"
    keyword?: string;
    smEmployeeId?: number;
    smTlEmployeeId?: number;
    smOnly?: boolean;  // default true
  }
) {
  const query = new URLSearchParams({
    page: String(params.page ?? 0),
    size: String(params.size ?? 20),
  });
  if (params.sort) query.set("sort", params.sort);

  const { page, size, sort, ...body } = params;
  return postDashboard<any>("/conversions", token, { smOnly: true, ...body }, query);
}

// 3. Completed Meeting Drilldown matching teamMetrics.meetings cards
export function fetchCompletedMeetingDrilldown(
  token: string,
  params: {
    fromDate: string; // e.g. IST Monday/MonthStart yyyy-MM-dd
    toDate: string;   // e.g. IST Sunday/MonthEnd yyyy-MM-dd
    page?: number;
    size?: number;
    sort?: string;    // default "meetingDate,desc"
    keyword?: string;
    meetingModes?: ("PHYSICAL" | "ONLINE" | "PHONE")[];
    smEmployeeId?: number;
    smTlEmployeeId?: number;
  }
) {
  const query = new URLSearchParams({
    page: String(params.page ?? 0),
    size: String(params.size ?? 20),
  });
  if (params.sort) query.set("sort", params.sort);

  return postDashboard<any>(
    "/meetings",
    token,
    {
      fromDate: params.fromDate,
      toDate: params.toDate,
      meetingStatuses: ["COMPLETED"],
      meetingConducted: ["CONDUCTED"],
      meetingModes: params.meetingModes,
      smOnly: true,
      keyword: params.keyword,
      smEmployeeId: params.smEmployeeId,
      smTlEmployeeId: params.smTlEmployeeId,
    },
    query
  );
}

// 4. Unified Task Drilldown matching pendingTask & todaysTask cards
export function fetchPendingTaskDrilldown(
  token: string,
  params: {
    taskScope: "PENDING" | "TODAY";
    taskType?: "LEAD_TASK" | "FOLLOW_UP_MEETING" | "MEETING_TASK";
    page?: number;
    size?: number;
    sort?: string;
    keyword?: string;
    meetingModes?: ("PHYSICAL" | "ONLINE" | "PHONE")[];
    smEmployeeId?: number;
    smTlEmployeeId?: number;
  }
) {
  const query = new URLSearchParams({
    page: String(params.page ?? 0),
    size: String(params.size ?? 20),
  });
  if (params.sort) query.set("sort", params.sort);
  const { page, size, sort, ...body } = params;
  return postDashboard<any>("/pending-tasks", token, { smOnly: true, ...body }, query);
}

// 5. Weekly Meeting Conducted Unique-Prospect Drilldown
export function fetchWeeklyMeetingProspectDrilldown(
  token: string,
  params: {
    weekStart?: string; // from WeeklyTrendPoint.weekStart
    fromDate?: string;
    toDate?: string;
    page?: number;
    size?: number;
    sort?: string;
    keyword?: string;
    meetingModes?: ("PHYSICAL" | "ONLINE" | "PHONE")[];
    smEmployeeId?: number;
    smTlEmployeeId?: number;
  }
) {
  const query = new URLSearchParams({
    page: String(params.page ?? 0),
    size: String(params.size ?? 20),
  });
  if (params.sort) query.set("sort", params.sort);
  const { page, size, sort, ...body } = params;
  return postDashboard<any>("/weekly-meetings/prospects", token, { smOnly: true, ...body }, query);
}
```

### 7.5 Loading, Empty, and Error States Handling

```ts
export interface DashboardUiState {
  loading: boolean;
  error: string | null;
  fieldErrors?: Record<string, string>;
  isEmptyHierarchy: boolean;
  isForbidden: boolean;
}

export function mapDashboardErrorToUi(err: unknown): Partial<DashboardUiState> {
  if (!(err instanceof DashboardApiError)) {
    return { error: "Unable to load dashboard. Please try again.", isForbidden: false };
  }
  if (err.status === 401) {
    // Trigger token refresh or redirect to login
    return { error: "Session expired. Please sign in again.", isForbidden: false };
  }
  if (err.status === 403) {
    return { error: "You do not have access to the requested team or employee.", isForbidden: true };
  }
  if (err.status === 400) {
    return {
      error: err.message,
      fieldErrors: err.fieldErrors,
      isForbidden: false,
    };
  }
  return { error: "Unexpected server error while loading dashboard.", isForbidden: false };
}

// Empty state detection helpers:
// - SM_TL with 0 active SMs: summary.teamMetrics.totalMembers === 0 && members.length === 0
//   (teamMetrics numeric cards will be 0; monthlyTrend still returns 4 months with count: 0)
// - Drilldown empty page: pageResponse.empty === true && pageResponse.totalElements === 0
```
