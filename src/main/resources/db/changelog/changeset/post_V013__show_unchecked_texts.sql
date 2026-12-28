-- From now on only the author sees texts with verified = false. Older texts stay visible until they are checked.
UPDATE post SET verified = true WHERE verified_date IS NULL;
UPDATE comment SET verified = true WHERE verified_date IS NULL;
