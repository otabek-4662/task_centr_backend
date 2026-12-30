# CHOYLASHAMIZ 1.0.7-rc — current sprint relation preservation

Version code 8. Inherits all 1.0.6-rc stability fixes and test scope; embedded web pin unchanged. No paid services, push, deploy, or production write.

A task already assigned to a completed sprint previously lacked its option in the edit selector. The form appeared to have no sprint; saving only its title ran the normal task PATCH, then sent DELETE to remove the completed sprint relation. The Android task edit now adds a missing current-sprint option only for that edit, using textContent and existing workspace metadata/fallback label. Creating a task still excludes completed sprints.

Exact prior generated 1.0.6 browser test RED: `renaming unexpectedly removed completed sprint`, actual DELETE count 1, expected 0. Same mocked end-to-end test GREEN: real PATCH title edit, no detach, relation preserved, selected current completed sprint, no completed sprint option on create. Earlier metadata delay/fail/retry/draft case also passed. Physical phone, login/SAF remain unverified. Native release signing by owner separately.
