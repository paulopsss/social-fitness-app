-- Workout types are reference data the app cannot work without, so they
-- belong in a real migration. The dev seed file (R__seed_data.sql) is not
-- loaded in production, so without this the type list would be empty.
INSERT INTO workout_types (name, category) VALUES
    ('Running', 'CARDIO'),
    ('Cycling', 'CARDIO'),
    ('Swimming', 'CARDIO'),
    ('Rowing', 'CARDIO'),
    ('Walking', 'CARDIO'),
    ('Hiking', 'CARDIO'),
    ('HIIT', 'CARDIO'),
    ('Spin Class', 'CARDIO'),
    ('Weightlifting', 'STRENGTH'),
    ('Powerlifting', 'STRENGTH'),
    ('Bodyweight', 'STRENGTH'),
    ('CrossFit', 'STRENGTH'),
    ('Yoga', 'FLEXIBILITY'),
    ('Pilates', 'FLEXIBILITY'),
    ('Stretching', 'FLEXIBILITY'),
    ('Soccer', 'SPORT'),
    ('Basketball', 'SPORT'),
    ('Tennis', 'SPORT'),
    ('Boxing', 'SPORT'),
    ('Tai Chi', 'MIND_BODY'),
    ('Dance', 'CARDIO'),
    ('Climbing', 'STRENGTH');
