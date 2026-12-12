-- Perfetto UI. Report one row per playback, including pauses as partial runs.
-- Count distinct SurfaceFlinger presents carrying this app's surface.
WITH runs AS (
  SELECT id, name, ts, ts + dur AS finish, dur
  FROM slice
  WHERE name GLOB 'PixelReveal/*' AND dur > 0
), frames AS (
  SELECT DISTINCT display_frame_token
  FROM actual_frame_timeline_slice JOIN process USING (upid)
  WHERE process.name = 'dev.connor.reveal.studio'
    AND display_frame_token > 0 AND dur > 0
    AND present_type NOT LIKE '%Dropped%'
), presents AS (
  SELECT DISTINCT f.ts + f.dur AS at_ns
  FROM actual_frame_timeline_slice f
  JOIN process p USING (upid)
  JOIN frames USING (display_frame_token)
  WHERE p.name GLOB '*surfaceflinger' AND f.dur > 0
    AND f.present_type NOT LIKE '%Dropped%'
), intervals AS (
  SELECT runs.*, at_ns,
         at_ns - lag(at_ns) OVER (PARTITION BY id ORDER BY at_ns) AS gap
  FROM runs LEFT JOIN presents ON at_ns BETWEEN ts AND finish
)
SELECT id, name, round(dur / 1e9, 3) AS seconds,
       count(at_ns) AS presents,
       CASE WHEN count(at_ns) > 1 THEN round(count(at_ns) * 1e9 / dur, 2) END AS presented_fps,
       round(max(gap) / 1e6, 2) AS worst_gap_ms,
       sum(CASE WHEN gap > 12500000 THEN 1 ELSE 0 END) AS gaps_over_12_5ms
FROM intervals
GROUP BY id, name, dur
ORDER BY id;
