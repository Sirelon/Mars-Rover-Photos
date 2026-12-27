#!/usr/bin/env python3
"""Collect an app-health snapshot from the Firebase BigQuery exports.

Usage:
  python3 .claude/skills/app-health/collect.py [--end YYYYMMDD] [--days 28]

Writes <store>/snapshots/<end-date>.json and prints its path. The store sits
outside the repository (the repo is public) at a path every worktree shares.
The snapshot holds two windows of equal length: `cur` (ending at --end,
default = newest GA4 export day) and `prev` (the window right before it).
"""
import argparse
import datetime as dt
import json
import pathlib
import subprocess
import sys

PROJECT = "mars-rover-photos"
GA = f"`{PROJECT}.analytics_153659024.events_*`"
CRASH = {
    "ANDROID": f"`{PROJECT}.firebase_crashlytics.com_sirelon_marsroverphotos_ANDROID`",
    "IOS": f"`{PROJECT}.firebase_crashlytics.com_sirelon_marsroverphotos_IOS`",
}
PERF = {
    "ANDROID": f"`{PROJECT}.firebase_performance.com_sirelon_marsroverphotos_ANDROID`",
    "IOS": f"`{PROJECT}.firebase_performance.com_sirelon_marsroverphotos_IOS`",
}
STORE = (pathlib.Path.home() / ".claude" / "projects"
         / "-Users-sirelon-Projects-MarsRoverPhotos" / "app-health")
OUT_DIR = STORE / "snapshots"


def bq(sql: str) -> list[dict]:
    res = subprocess.run(
        ["bq", f"--project_id={PROJECT}", "query", "--nouse_legacy_sql",
         "--format=json", "--max_rows=10000", sql],
        capture_output=True, text=True,
    )
    if res.returncode != 0:
        sys.exit(f"bq failed:\n{res.stderr or res.stdout}\nSQL:\n{sql}")
    out = res.stdout.strip()
    return json.loads(out[out.index("["):]) if "[" in out else []


def ymd(d: dt.date) -> str:
    return d.strftime("%Y%m%d")


def num(v):
    if v is None:
        return None
    f = float(v)
    return int(f) if f.is_integer() else round(f, 3)


def clean(rows):
    return [{k: (num(v) if isinstance(v, str) and v.replace(".", "", 1).lstrip("-").isdigit() else v)
             for k, v in r.items()} for r in rows]


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--end")
    ap.add_argument("--days", type=int, default=28)
    a = ap.parse_args()

    end_s = a.end or bq(f"SELECT MAX(_TABLE_SUFFIX) m FROM {GA}")[0]["m"]
    end = dt.datetime.strptime(end_s, "%Y%m%d").date()
    n = a.days
    cur_start = end - dt.timedelta(days=n - 1)
    prev_end = cur_start - dt.timedelta(days=1)
    prev_start = prev_end - dt.timedelta(days=n - 1)
    win = (f"IF(PARSE_DATE('%Y%m%d', event_date) >= DATE '{cur_start}', 'cur', 'prev')")
    ga_range = f"_TABLE_SUFFIX BETWEEN '{ymd(prev_start)}' AND '{ymd(end)}'"
    ts_range = (f"event_timestamp >= TIMESTAMP('{prev_start}') AND "
                f"event_timestamp < TIMESTAMP('{end + dt.timedelta(days=1)}')")
    ts_win = f"IF(DATE(event_timestamp) >= DATE '{cur_start}', 'cur', 'prev')"

    q = {}

    # Users, new users, sessions, engagement, uninstalls — per platform + ALL.
    q["overview"] = f"""
      WITH e AS (
        SELECT {win} w, platform p, user_pseudo_id u, event_name n,
          (SELECT value.int_value FROM UNNEST(event_params) WHERE key='ga_session_id') sid,
          (SELECT value.int_value FROM UNNEST(event_params) WHERE key='engagement_time_msec') eng
        FROM {GA} WHERE {ga_range})
      SELECT w, IFNULL(p, 'ALL') platform,
        COUNT(DISTINCT u) users,
        COUNT(DISTINCT IF(n='first_open', u, NULL)) new_users,
        COUNT(DISTINCT IF(sid IS NOT NULL, CONCAT(u, '-', CAST(sid AS STRING)), NULL)) sessions,
        ROUND(SUM(IFNULL(eng, 0)) / 60000, 1) engagement_min,
        COUNT(DISTINCT IF(n='app_remove', u, NULL)) uninstalls,
        COUNT(DISTINCT IF(n='app_clear_data', u, NULL)) clear_data
      FROM e GROUP BY GROUPING SETS ((w, p), (w)) ORDER BY w, platform"""

    # Daily active users — for avg DAU, stickiness and the trend line.
    q["daily"] = f"""
      SELECT event_date date, platform, COUNT(DISTINCT user_pseudo_id) dau,
        COUNT(DISTINCT IF(event_name='first_open', user_pseudo_id, NULL)) new_users
      FROM {GA} WHERE {ga_range} GROUP BY 1, 2 ORDER BY 1, 2"""

    # Every event: count + users per window and platform.
    q["events"] = f"""
      SELECT {win} w, platform, event_name, COUNT(*) c, COUNT(DISTINCT user_pseudo_id) u
      FROM {GA} WHERE {ga_range} GROUP BY 1, 2, 3 ORDER BY c DESC"""

    # Retention of first_open cohorts that have had 7 full days to return.
    q["retention"] = f"""
      WITH f AS (
        SELECT user_pseudo_id u, platform p, MIN(PARSE_DATE('%Y%m%d', event_date)) d0
        FROM {GA} WHERE {ga_range} AND event_name='first_open' GROUP BY 1, 2),
      a AS (SELECT DISTINCT user_pseudo_id u, PARSE_DATE('%Y%m%d', event_date) d
            FROM {GA} WHERE {ga_range} AND event_name IN ('user_engagement','session_start','screen_view'))
      SELECT IF(d0 >= DATE '{cur_start}', 'cur', 'prev') w, IFNULL(p, 'ALL') platform,
        COUNT(DISTINCT f.u) cohort,
        COUNT(DISTINCT IF(a.d = DATE_ADD(d0, INTERVAL 1 DAY), f.u, NULL)) d1,
        COUNT(DISTINCT IF(a.d BETWEEN DATE_ADD(d0, INTERVAL 1 DAY) AND DATE_ADD(d0, INTERVAL 7 DAY), f.u, NULL)) week1
      FROM f LEFT JOIN a ON a.u = f.u
      WHERE d0 <= DATE '{end - dt.timedelta(days=7)}'
      GROUP BY GROUPING SETS ((w, p), (w)) ORDER BY w, platform"""

    # New-user activation funnel (same user, anywhere in the window).
    q["funnel"] = f"""
      WITH e AS (SELECT {win} w, platform p, user_pseudo_id u, event_name n FROM {GA} WHERE {ga_range}),
      nu AS (SELECT DISTINCT w, p, u FROM e WHERE n='first_open')
      SELECT nu.w, IFNULL(nu.p, 'ALL') platform,
        COUNT(DISTINCT nu.u) first_open,
        COUNT(DISTINCT IF(n='rover_selected', nu.u, NULL)) rover_selected,
        COUNT(DISTINCT IF(n='PhotoSeen', nu.u, NULL)) photo_seen,
        COUNT(DISTINCT IF(n='tap_fullscreen_photo', nu.u, NULL)) fullscreen,
        COUNT(DISTINCT IF(n IN ('FavoritePhoto','SavePhoto','SharePhoto'), nu.u, NULL)) fav_save_share
      FROM nu LEFT JOIN e ON e.u = nu.u AND e.w = nu.w
      GROUP BY GROUPING SETS ((nu.w, nu.p), (nu.w)) ORDER BY 1, 2"""

    # App version mix over the last 7 days of the current window.
    q["versions"] = f"""
      SELECT platform, app_info.version version, COUNT(DISTINCT user_pseudo_id) users
      FROM {GA} WHERE _TABLE_SUFFIX BETWEEN '{ymd(end - dt.timedelta(days=6))}' AND '{ymd(end)}'
      GROUP BY 1, 2 ORDER BY users DESC"""

    q["countries"] = f"""
      SELECT {win} w, geo.country country, COUNT(DISTINCT user_pseudo_id) users
      FROM {GA} WHERE {ga_range} GROUP BY 1, 2
      QUALIFY ROW_NUMBER() OVER (PARTITION BY w ORDER BY users DESC) <= 10 ORDER BY w, users DESC"""

    q["acquisition"] = f"""
      SELECT {win} w, platform, IFNULL(traffic_source.source, '(none)') source,
        IFNULL(traffic_source.medium, '(none)') medium, COUNT(DISTINCT user_pseudo_id) new_users
      FROM {GA} WHERE {ga_range} AND event_name='first_open' GROUP BY 1, 2, 3, 4
      ORDER BY new_users DESC"""

    # --- Product usage -------------------------------------------------------------------------
    # Screen reach: users and views per screen (`firebase_screen` = ScreenNames in
    # presentation/navigation/ScreenTracking.kt). A new screen shows up here with no code change.
    q["screens"] = f"""
      SELECT {win} w, platform,
        IFNULL((SELECT value.string_value FROM UNNEST(event_params) WHERE key='firebase_screen'), '(none)') screen,
        COUNT(*) views, COUNT(DISTINCT user_pseudo_id) users
      FROM {GA} WHERE {ga_range} AND event_name='screen_view'
      GROUP BY 1, 2, 3 ORDER BY w, users DESC"""

    # Photo actions by the screen they happen on (photos feed, viewer, favorites, popular, dig).
    q["actions"] = f"""
      SELECT {win} w, event_name,
        IFNULL((SELECT value.string_value FROM UNNEST(event_params) WHERE key='firebase_screen'), '(none)') screen,
        COUNT(*) c, COUNT(DISTINCT user_pseudo_id) u
      FROM {GA} WHERE {ga_range}
        AND event_name IN ('PhotoSeen','tap_fullscreen_photo','Scale','FavoritePhoto','SavePhoto','SharePhoto','dig_swipe')
      GROUP BY 1, 2, 3 ORDER BY w, event_name, c DESC"""

    # Per rover: every event is credited to the rover of the session's latest screen_view
    # (`rover_id` param on photos / photo_detail / mission_info / filters). Screens without a
    # rover (Popular, Favorites, Dig) credit 'none'. PhotoSeen has no rover param of its own.
    rover_name = ("CASE r WHEN '3' THEN 'Perseverance' WHEN '4' THEN 'InSight' WHEN '5' THEN 'Curiosity' "
                  "WHEN '6' THEN 'Opportunity' WHEN '7' THEN 'Spirit' WHEN '8' THEN 'Viking 1' "
                  "WHEN '9' THEN 'Viking 2' WHEN '10' THEN 'Ingenuity' WHEN '11' THEN 'Phoenix' "
                  "WHEN '12' THEN 'Pathfinder' WHEN '13' THEN 'Sojourner' "
                  "ELSE IFNULL(r, 'none') END")
    q["rovers"] = f"""
      WITH e AS (
        SELECT {win} w, user_pseudo_id u, event_timestamp ts, event_name n,
          (SELECT value.int_value FROM UNNEST(event_params) WHERE key='ga_session_id') sid,
          (SELECT value.int_value FROM UNNEST(event_params) WHERE key='engagement_time_msec') eng,
          (SELECT value.string_value FROM UNNEST(event_params) WHERE key='firebase_screen') screen,
          IF(event_name='screen_view',
             IFNULL((SELECT value.string_value FROM UNNEST(event_params) WHERE key='rover_id'), 'none'),
             NULL) sv_rover
        FROM {GA} WHERE {ga_range}),
      a AS (
        SELECT *, LAST_VALUE(sv_rover IGNORE NULLS) OVER (
          PARTITION BY u, sid ORDER BY ts ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) r
        FROM e)
      SELECT w, {rover_name} rover,
        COUNT(DISTINCT IF(n='screen_view' AND screen='photos', u, NULL)) feed_users,
        COUNTIF(n='screen_view' AND screen='photos') feed_opens,
        COUNT(DISTINCT IF(n='PhotoSeen', u, NULL)) seen_users,
        COUNTIF(n='PhotoSeen') photos_seen,
        COUNTIF(n IN ('FavoritePhoto','SavePhoto','SharePhoto')) fav_save_share,
        ROUND(SUM(IFNULL(eng, 0)) / 60000, 1) engagement_min
      FROM a WHERE r IS NOT NULL GROUP BY 1, 2 ORDER BY w, photos_seen DESC"""

    # Dig deck (feature flag `dig_enabled`, on for app 5.7.0+). One row per user who opened Dig or
    # swiped, with device and country so the report can drop testers and store robots, plus the
    # eligible audience: users on 5.7.0 or newer. `hints` counts decks that showed the swipe hint.
    ver = ("(SAFE_CAST(SPLIT(app_info.version, '.')[SAFE_OFFSET(0)] AS INT64) * 10000 + "
           "IFNULL(SAFE_CAST(SPLIT(app_info.version, '.')[SAFE_OFFSET(1)] AS INT64), 0) * 100)")
    q["dig_users"] = f"""
      SELECT platform, user_pseudo_id user, ANY_VALUE(geo.country) country,
        ANY_VALUE(device.mobile_model_name) model, MAX(app_info.version) version,
        MIN(event_date) first_day, COUNT(DISTINCT event_date) days,
        COUNTIF(event_name='screen_view') opens,
        COUNTIF(event_name='dig_swipe') swipes,
        COUNTIF(event_name='dig_swipe' AND (SELECT value.string_value FROM UNNEST(event_params) WHERE key='action')='keep') keeps,
        COUNTIF(event_name='dig_swipe' AND (SELECT value.string_value FROM UNNEST(event_params) WHERE key='action')='skip') skips,
        COUNTIF(event_name='dig_swipe' AND (SELECT value.string_value FROM UNNEST(event_params) WHERE key='action')='undo') undos,
        COUNTIF(event_name='dig_hint_shown') hints
      FROM {GA} WHERE _TABLE_SUFFIX BETWEEN '{ymd(cur_start)}' AND '{ymd(end)}'
        AND (event_name IN ('dig_swipe','dig_hint_shown') OR (event_name='screen_view'
             AND (SELECT value.string_value FROM UNNEST(event_params) WHERE key='firebase_screen')='dig'))
      GROUP BY 1, 2 ORDER BY swipes DESC LIMIT 200"""
    q["dig_eligible"] = f"""
      SELECT platform, COUNT(DISTINCT user_pseudo_id) users
      FROM {GA} WHERE _TABLE_SUFFIX BETWEEN '{ymd(cur_start)}' AND '{ymd(end)}' AND {ver} >= 50700
      GROUP BY 1"""

    # Ad fill per user, not per event: a banner the SDK refreshes every ~60 s logs a failure each
    # time, so one device that never gets an ad can own most `ad_load_failed` events. `requested`
    # is users with any ad_loaded or ad_load_failed; `filled` got at least one ad; `never_filled`
    # only failed. `top_user_failed` is the biggest single user's share of failure events.
    q["ads"] = f"""
      WITH u AS (
        SELECT {win} w, platform p, user_pseudo_id u,
          COUNTIF(event_name='ad_loaded') loaded, COUNTIF(event_name='ad_load_failed') failed,
          COUNTIF(event_name='ad_impression') impressions
        FROM {GA} WHERE {ga_range} AND event_name IN ('ad_loaded','ad_load_failed','ad_impression')
        GROUP BY 1, 2, 3)
      SELECT w, p platform,
        COUNTIF(loaded + failed > 0) requested,
        COUNTIF(loaded > 0) filled,
        COUNTIF(loaded = 0 AND failed > 0) never_filled,
        COUNTIF(impressions > 0) impression_users,
        SUM(loaded) loaded_events, SUM(failed) failed_events, SUM(impressions) impressions,
        MAX(failed) top_user_failed
      FROM u GROUP BY 1, 2 ORDER BY 1, 2"""

    # Photos that did not load (`photo_load_failed`, from the release after 5.8.0), per mission, host,
    # error type and OS version. The app sends it at the first failed photo and at the fifth, so
    # `many_users` had five or more fail and `blank_users` had five or more fail and none load.
    q["photo_failures"] = f"""
      WITH e AS (
        SELECT {win} w, platform, user_pseudo_id u, app_info.version v,
          SPLIT(device.operating_system_version, '.')[SAFE_OFFSET(0)] os,
          (SELECT value.string_value FROM UNNEST(event_params) WHERE key='rover_id') r,
          (SELECT value.string_value FROM UNNEST(event_params) WHERE key='host') host,
          (SELECT value.string_value FROM UNNEST(event_params) WHERE key='error_type') error_type,
          (SELECT value.string_value FROM UNNEST(event_params) WHERE key='reason') reason,
          (SELECT value.int_value FROM UNNEST(event_params) WHERE key='photos_failed') failed,
          (SELECT value.int_value FROM UNNEST(event_params) WHERE key='photos_loaded') loaded
        FROM {GA} WHERE {ga_range} AND event_name='photo_load_failed')
      SELECT w, platform, os, {rover_name} rover, host, error_type,
        COUNT(DISTINCT u) users,
        COUNT(DISTINCT IF(failed >= 5, u, NULL)) many_users,
        COUNT(DISTINCT IF(failed >= 5 AND loaded = 0, u, NULL)) blank_users,
        STRING_AGG(DISTINCT v, ', ') versions, ANY_VALUE(reason) reason
      FROM e GROUP BY 1, 2, 3, 4, 5, 6 ORDER BY w, blank_users DESC, users DESC"""

    # Crashes, per platform whose Crashlytics export table exists.
    crash_tables = bq("SELECT table_name FROM `mars-rover-photos.firebase_crashlytics.INFORMATION_SCHEMA.TABLES`")
    exported = {r["table_name"].rsplit("_", 1)[-1] for r in crash_tables}
    for plat, table in CRASH.items():
        if plat not in exported:
            continue
        q[f"crashes_{plat.lower()}"] = f"""
          SELECT {ts_win} w, is_fatal, COUNT(*) events, COUNT(DISTINCT installation_uuid) installs
          FROM {table} WHERE {ts_range} GROUP BY 1, 2 ORDER BY 1, 2"""
        q[f"crash_issues_{plat.lower()}"] = f"""
          SELECT {ts_win} w, issue_id, ANY_VALUE(issue_title) title, ANY_VALUE(issue_subtitle) subtitle,
            LOGICAL_OR(is_fatal) fatal, COUNT(*) events, COUNT(DISTINCT installation_uuid) installs,
            STRING_AGG(DISTINCT application.display_version, ', ') versions
          FROM {table} WHERE {ts_range} GROUP BY 1, 2
          QUALIFY ROW_NUMBER() OVER (PARTITION BY w ORDER BY events DESC) <= 8 ORDER BY w, events DESC"""

    # Performance: cold start and network failures.
    # App start leaves out radio_type ETHERNET: phones have no Ethernet port, and those rows come
    # from wired lab devices doing a first launch after a fresh install (SIR-222, see SKILL.md).
    for plat, table in PERF.items():
        q[f"app_start_{plat.lower()}"] = f"""
          SELECT {ts_win} w, COUNT(*) n,
            APPROX_QUANTILES(trace_info.duration_us, 100)[OFFSET(50)] / 1000 p50_ms,
            APPROX_QUANTILES(trace_info.duration_us, 100)[OFFSET(90)] / 1000 p90_ms
          FROM {table} WHERE {ts_range} AND event_type='DURATION_TRACE' AND event_name='_app_start'
            AND radio_type != 'ETHERNET'
          GROUP BY 1 ORDER BY 1"""
        q[f"network_{plat.lower()}"] = f"""
          SELECT {ts_win} w, event_name host, COUNT(*) requests,
            COUNTIF(network_info.response_code >= 400 OR network_info.response_code IS NULL) failed,
            APPROX_QUANTILES((network_info.response_completed_time_us), 100)[OFFSET(50)] / 1000 p50_ms
          FROM {table} WHERE {ts_range} AND event_type='NETWORK_REQUEST'
          GROUP BY 1, 2 HAVING requests >= 20 ORDER BY 1, requests DESC"""

    data = {}
    for name, sql in q.items():
        print(f"  querying {name}…", file=sys.stderr)
        data[name] = clean(bq(sql))

    snap = {
        "generated_at": dt.datetime.now(dt.timezone.utc).isoformat(timespec="seconds"),
        "windows": {"cur": [str(cur_start), str(end)], "prev": [str(prev_start), str(prev_end)]},
        "days": n,
        "data": data,
    }
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    path = OUT_DIR / f"{end}.json"
    path.write_text(json.dumps(snap, indent=1, ensure_ascii=False) + "\n")
    print(path)


if __name__ == "__main__":
    main()
