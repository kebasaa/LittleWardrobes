package io.github.kebasaa.littlewardrobes.data.db

// The fixed choices of the data model (work_plan.md B3). The names are the stored values: never
// rename one. `InventoryKind` and `Season` are in `reference/inventory`.

enum class Gender { BOY, GIRL, NEUTRAL }

/** Which growth curves are shown for a child with gender NEUTRAL (CHD-03). */
enum class ReferenceSex { BOY, GIRL, BOTH }

/** Which label of a size comes first (CHD-04). The stored size is the same slot either way. */
enum class SizeSystem { EU, AGE }

enum class DueDateBasis { LAST_PERIOD, ULTRASOUND, OTHER }

enum class PregnancyStatus { ONGOING, BORN, CLOSED }

enum class PregnancyEntryKind { CHECKUP, ULTRASOUND, TEST, OTHER }

enum class TransferMode { COPY, MOVE }

/** What a phone of the household may do (SYNC-15). A VIEWER receives everything and changes nothing. */
enum class DeviceRole { FULL, VIEWER }

enum class ClothingSizeSource { MANUAL, ACCEPTED_PREDICTION }

/** The same values as in `assets/reference/milestones/catalogue.csv` (B6). */
enum class MilestoneDomain { GROSS_MOTOR, FINE_MOTOR, LANGUAGE, SOCIAL, COGNITIVE }

enum class TimelineEventType { CHILD_PHOTO, OTHER }

/** REPORT keeps photographed papers apart from the pictures of the child (PREG-04, CHD-08). */
enum class MediaRole { PICTURE, REPORT }
