# In-game acceptance checklist — NOT RUN

Checks completed here: 11 assignment checks, 10 arrival checks, 7 palette checks and
17 request-limiter/concurrency checks. The 15-case persistence suite, 10-case packet-shape
suite, full source build and development Mixin target scan still require the external
Recruits/Forge dependencies. These checks do not replace the tests below.

Use Forge 1.20.1, Recruits 1.15.2 and this addon on both client and server.

| Test | Action | Required result | Status |
|---|---|---|---|
| A | Five bowmen, five BOWMAN posts, Fill Positions | Five compatible occupants | Not run |
| B | Ten bowmen, five posts | Five occupants and five reserves | Not run |
| C | Auto Fill OFF, kill one occupant, then Fill Positions | Post survives; only one reserve replaces him after the command | Not run |
| D | Auto Fill ON, kill one occupant | One replacement within the controller interval; others stay | Not run |
| E | Five defenders, five reserves, Hold Posts ON; native move and formation | Only the reserves move; formation slots exclude defenders | Not run |
| F | Hold Posts ON; fire/hold fire, shields, targets, stance | Combat controls respond; defenders do not relocate | Not run |
| G | Hold Posts OFF, move and form whole group | Everyone obeys; defensive plan and assignments survive | Not run |
| H | After G, turn Hold Posts ON | Saved assignments return to their posts | Not run |
| I | Save, restart, logout/login and unload/reload | Identity, posts, dimensions, roles, facing, settings and assignments survive | Not run |
| J | Two garrisons and one normal group, including mixed selection | Group data independent; normal group unaffected by garrison orders | Not run |
| K | Convert a group with any native icon | Its icon becomes the Recruits shield in both group views; removing the designation restores the original | Not run |
| L | Set every group color from the palette, save and reconnect | Shield color matches the chosen Recruits faction color and persists | Not run |
| M | Use Remove all positions on one of two garrisons | Selected plan is empty and defenders released; designation, color and other garrison remain | Not run |
| N | Send another owner's group UUID in every action packet | Entire request is rejected; no target changes and one rate-limited warning identifies the authenticated sender | Not run |
| O | Replay Fill, toggles and sync packets at high rate | Assignments remain unique; action budgets reject excess work; repeated sync does not amplify outbound traffic | Not run |
| P | Send invalid enum ordinals, counts, duplicate UUIDs, trailing bytes and non-canonical unused fields | Packet/request is rejected without a server crash or state change | Not run |
| Q | Start with one malformed post beside valid saved posts and preserve a backup | Valid posts load; malformed entry is logged; future schema refuses startup rather than rewriting data | Not run |
| R | Run repeated fill/death/movement/logout under TickWeave | No concurrent modification, duplicate assignment, stale lock or deadlock | Not run |

Additional checks: unauthorized packets cannot edit another owner's group; blocked
placement rejected; Escape cancels; markers show only selected groups/current dimension;
server starts without client-class loading; no stale lock after removing an unloaded
recruit's post; native charge does not pull defenders out; mounted/special troops;
unreachable posts; group rename/split/merge; empty-group UI; coexistence with Workers
and the actual RTS camera addon.


0.3.0 retest: Fill Positions without a follow-up order; exact post arrival on positive
and negative coordinates; garrison group icons become tinted shields in both views
appear in both group views; Remove Garrison releases troops and preserves the native group.
