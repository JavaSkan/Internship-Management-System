CREATE TABLE user_profile_pictures (
    user_id uuid PRIMARY KEY REFERENCES ims_users(user_id) ON DELETE CASCADE,
    mime_type text NOT NULL CHECK (mime_type IN ('image/jpeg', 'image/png')),
    image_bytes bytea NOT NULL CHECK (octet_length(image_bytes) BETWEEN 1 AND 2097152)
);
