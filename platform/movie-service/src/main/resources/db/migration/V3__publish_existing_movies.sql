WITH snapshots AS (
    SELECT gen_random_uuid() AS event_id, m.* FROM movie m
)
INSERT INTO outbox_event(event_id,topic,event_key,payload,status,attempts,next_attempt_at,created_at)
SELECT event_id,
       'movie-catalogue-updated',
       movie_id::text,
       jsonb_build_object(
           'eventId', event_id,
           'eventType', 'movie.catalogue_changed',
           'aggregateId', movie_id::text,
           'occurredAt', updated_at,
           'data', jsonb_build_object(
               'movieId', movie_id,
               'title', title,
               'description', description,
               'language', language,
               'genre', genre,
               'durationMinutes', duration_minutes,
               'rating', rating,
               'releaseDate', release_date,
               'posterUrl', poster_url,
               'status', status,
               'version', 0,
               'updatedAt', updated_at
           )
       )::text,
       'PENDING', 0, now(), now()
FROM snapshots;
