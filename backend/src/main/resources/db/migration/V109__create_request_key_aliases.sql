CREATE TABLE request_key_aliases (
    service_id uuid NOT NULL REFERENCES services (id),
    number     int  NOT NULL CONSTRAINT request_key_aliases_number_is_positive CHECK (number > 0),
    request_id uuid NOT NULL REFERENCES service_requests (id) ON DELETE CASCADE,
    PRIMARY KEY (service_id, number)
);

CREATE INDEX request_key_aliases_request_id_idx ON request_key_aliases (request_id);

ALTER TABLE request_activity
    DROP CONSTRAINT request_activity_kind_is_known,
    ADD CONSTRAINT request_activity_kind_is_known
        CHECK (kind IN ('STATUS_CHANGED', 'ASSIGNEE_CHANGED', 'PRIORITY_CHANGED', 'COMMENTED', 'APPROVAL_DECIDED',
                        'PROBLEM_LINKED', 'CHANGE_PLANNED', 'LABELS_CHANGED', 'TEAM_CHANGED', 'MOVED'));

ALTER TABLE request_activity
    DROP CONSTRAINT request_activity_names_fit_the_kind,
    ADD CONSTRAINT request_activity_names_fit_the_kind CHECK (
        CASE kind
            WHEN 'STATUS_CHANGED' THEN from_name IS NOT NULL AND to_name IS NOT NULL
            WHEN 'MOVED' THEN from_name IS NOT NULL AND to_name IS NOT NULL
            WHEN 'TEAM_CHANGED' THEN true
            ELSE from_name IS NULL AND to_name IS NULL
        END
    );
