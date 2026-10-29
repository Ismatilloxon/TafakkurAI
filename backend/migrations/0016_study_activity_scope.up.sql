CREATE INDEX entity_state_study_scope ON entity_state (
    user_id, (payload->>'kind'), (payload->>'category_id'), (payload->>'localDate')
) WHERE entity = 'activityEvent' AND feature = 'islamic_study' AND NOT deleted;
