# Features

What DX-OS can do, in five groups and in plain words.
Each feature is matched with its test in the [evidence matrix](https://khuongspring.github.io/DX-OS/docs/evidence-matrix) (Vietnamese); the known limits are in [`BACKLOG.md`](../../dynamic-core/BACKLOG.md) (Vietnamese).

## Model declaration

The business lives in one model file; DX-OS builds the records, data tables, accounts, roles, lists and forms from it.
A file written in the older style still runs, and a command moves it to the new style after previewing what will change.

| Feature | What it does |
|---|---|
| Extend a template | The file holds only what differs from a ready template; the control panel shows the whole model, and previews, tries and edits it in the form like any other file |
| Readable record codes | A code pattern of a prefix, the year and a running number; each record gets its own code, even when many people submit at once |
| Data rules | True/false, dates, multiple choices, limits, string patterns and required-when conditions are declared in the file; the database refuses wrong values too |
| Files required when needed | A document is asked for only in the declared case, such as a doctor's note for sick leave; without the file the record cannot be saved |
| Who fills what, and when | A field can be reserved for the role that fills it, such as a payment date filled by the cashier; the submitter edits the record only in the declared states |
| Unit of the submitter | Submitters can be limited to their own units; the box is filled in for someone who belongs to one unit |
| Prefilled values | The form shows the declared default values, such as the day of creation or the person signed in, to change when needed; a field that takes the time of creation is filled in on saving |
| No repeats across fields | Declare two to five fields that must not repeat together, such as one signup per person for each round; the plan tells how many rows already repeat |
| Choose several records | One record names several other records, such as the people taking part; a record that is still named cannot be deleted |
| Computed fields | A value worked out from other fields, added up from child lines or copied from a related record; the server fills it and people cannot edit it |
| Records with several lines | One form takes all the lines at once; the lines are printed in papers, written to the history and exported with the CSV |
| Compare two fields | A condition can compare two fields of the same record, such as an end date that is not before the start date |
| Customizable workflows | Three ready templates (approval, a task to handle, a booking by time slot with a capacity check), add or remove steps, give them to a role, or declare your own |
| Rules of a step | A step can open only when the record meets a condition; refusing and returning need a reason; nobody approves their own record; an action that asks for a field that is still empty shows a dimmed button that names the field |
| Deadlines | Counted in working hours and days off, different by priority or kind of work, or taken from a date and time in the record; an overdue record can be reported to other roles level by level |
| Handler named in the record | An action reserved for the person named in a field of the record, or one that needs two or more parties to agree before the record moves; when the record is edited in the meantime, the other parties that have agreed must agree again |
| Change the business with data in place | Preview the impact, see risk warnings, keep data when renaming and go back to the previous version; records still open finish under the workflow rules they were submitted with, except labels, handler roles, the fields an action asks for and who is designated, which follow the newest version; closed records keep their values and do not hold up a new rule of a field, except a rule against repeats |

## Authoring a model without writing the file

The administrator describes the model in words; the one who applies it is always an administrator.

| Feature | What it does |
|---|---|
| Describe it in words | In the control panel the AI asks about what is missing, checks the file and saves it as a draft; it can create a new model or edit a running one |
| Your own AI assistant | Connect the assistant on your machine to the install to author; see or cut the connection in the control panel |
| Review before applying | A summary in words, what was left out, the workflow drawn, the permission table and the impact on data |
| Trial run and test scenarios | Run a draft on a temporary copy as each role without touching real records; a test scenario travels with the model and can run before it is applied |
| Ask the AI to review a draft | An independent pass points out what looks doubtful against what was asked; the warnings are for reference only |
| AI is optional | Without an AI service the platform runs in full; when one is set up, the screen says where the content is sent and the connection can be tested |

## Permissions and traces

| Feature | What it does |
|---|---|
| Row-level permissions | Each role sees and edits only its own work, its unit’s, or what is assigned to it |
| A verifiable trace | The history of a record is a chain with a check; if a line is deleted, inserted or has its core edited (action, status, time, actor), one command points to that line |
| Data catalog | One page says where the data of each model lives, who can see it, where it comes from and goes, what each field is used for, and how complete and fresh the data is |
| Archiving old records | Records closed a long time ago are written to an archive every day; the archive can be checked and queried with DuckDB |

## Extension and connection

| Feature | What it does |
|---|---|
| Reporting outward | Every change of a record goes to a web address or a chat channel (Mattermost, Slack), signed so the receiver can check it and sent again when the receiver fails |
| Open to outside applications | Each model has its own API document that follows the model; an outside service registers with exactly one role and its own secret; an interface on another domain signs users in with OIDC (Authorization Code with PKCE) |
| Try the API | The documentation site shows the OpenAPI description of the core and sends a request to your own installation |
| A control panel for deployers | Ready templates, a model editor (write the file or build it in a form with a workflow diagram), drafts, plan preview, apply, history, user management and record statistics |
| Import from a spreadsheet | One command turns the rows of a CSV file into records, each through the full permissions, rules and workflow; a wrong row is reported with its reason; sending the same file again creates no duplicates |
| Device readings over MQTT (optional) | Add a broker and a small bridge; a message becomes a record through the right permissions and workflow; sent twice it makes one record, and if the core stops the messages are kept |
| Ready metrics (optional) | Turn on a Prometheus already wired to the core metrics for records, due dates, the event queue and model applies |
| Group and administer by project | When several systems share one install, models and outside applications are grouped by project; a project administrator assigns roles to members without rights over the whole system; this divides the administration and does not separate data |
| Print papers from records | The model file declares a template of a certificate, slip or minutes; the record becomes a Vietnamese PDF for the right viewer, printable only in the states the template allows; a table of lines has a total row and an amount can be read out in Vietnamese words |

## Use and operation

| Feature | What it does |
|---|---|
| Interface from the declaration | The model file chooses icons, menu groups, columns, default sorting, how forms are grouped and hints; pick many records and handle them together, each still through every rule |
| View by status, search and export | A list of a workflow can be viewed as a table by status; search by words without typing accents; export CSV with exactly what the viewer may see |
| An inbox that updates itself | When a record changes, the open inbox, list, calendar and detail page refresh themselves; approvers see who sent a record, an overdue record also shows for the role it was reported to, and submitters see the records they sent |
| No decision on an old copy | When a record or one of its lines changes while its handler is reading it, the decision is refused so they can look again; the note being typed is kept, even when the connection drops |
| Statistics and reports | Records by status, handling time and the share closed on time; grouped by person, unit, category or month, filtered by status and date range |
| Booking calendar | People who may see the list of rooms or devices read the name on each booking and can view one room alone; drag to book or to change the time |
| Try it at once | One command creates a trial account for each role and sample records in several states |
| Retire a model | A retired model can still be read but not written; reopening moves the deadlines by the time it was retired; remove it when it is no longer needed, and its history stays |
| Simple install and operation | One command to install, one to run; checkable backups, services restart themselves, attachments are scanned for malware, and operating metrics are readable by the monitoring tool you already have |
| Single sign-on | Through Keycloak; administrators can be required to enter a one-time code |
| [Business assistant](../../../assistant/README.md) (Vietnamese) | An AI model the team trained itself, running with the install; it reads the content of a record to suggest how to fill it in, with the words it relied on, and points out records to review; the user confirms before saving |
| My agent | Each person connects the AI assistant on their machine to ask what is waiting and what a record is missing; it reads the records that person can see, of the types an administrator opened, and where allowed prepares a new record, a change or a step with its grounds; the person reviews, edits and submits it |

## Twelve ready templates

You can pick them at once in the control panel: student one-stop service, technical support, equipment incident, room booking, IT service access, equipment loan, notes, an asset register, clinic appointments, retail returns, purchase requests with multiple item lines and leave requests.
