-- Replace placeholder bcrypt hash from V2 with verified $2a$10$ hash for "Password123!"
UPDATE users
SET password_hash = '$2a$10$HnXDajrDZvr.s.LI/fisG.Fr.7mxecdKjZOTxhHbdnEO88m8chHJa',
    is_active = true,
    email_verified = true
WHERE email IN ('investor@xub.com', 'ideator@xub.com', 'executor@xub.com', 'expert@xub.com');
