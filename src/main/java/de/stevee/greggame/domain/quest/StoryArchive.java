package de.stevee.greggame.domain.quest;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Recovered records are granted by the current world's claimed quest rewards. */
public final class StoryArchive {
    public record Subchapter(String title, String text) { }

    public record Record(String id, String title, String source, String milestone, List<Subchapter> subchapters) {
        public Record {
            subchapters = List.copyOf(subchapters);
        }
    }

    private static final List<Record> MAIN_STORY = List.of(
            new Record("last-shift", "The Last Shift", "Research Station · Local recording", "main.starter-wood", List.of(
                    new Subchapter("The Last Calls", """
                        In the late 21st century, Earth’s industrial civilization collapsed—not in fire, but in silence. The night crew at this station heard it happen on the radio. First a mine called to ask why its haulers had parked in the middle of a shift. Then an orbital refinery requested permission to cool its furnaces. The operator gave permission three times. Nobody acknowledged it.

                        The station kept its lights for six more hours. In that time someone carried a sealed case down to the emergency shelter and wrote across the lid in grease pencil: FOR WHOEVER CAN STILL WORK.
                        """),
                    new Subchapter("The Emergency Shelter", """
                        You wake beside that case. Through the shelter grate you can see saplings coming up through the concrete. There is a smear of grease pencil on the heel of your hand. The case opens at your touch. Inside is a tool that feels warm despite the cold room. It shows a diagram of a hand, a tree, and five pieces of wood.

                        The shelter log hangs beside the door. The last line records two people arriving and one leaving. Whoever kept the count marked it in pencil, then went over it again in ink. The date column ends at midnight.

                        At the foot of the diagram, four words survive in a language you can read.

                        Gather. Smelt. Build. Endure.
                        """))),
            new Record("cold-workshop", "Instructions for a Cold Workshop", "Stone Furnace · Service note", "main.workshop", List.of(
                    new Subchapter("A Furnace Without Mains Power", """
                        The Omni Tool recognizes your furnace by the heat in its walls. A panel that looked blank a moment ago displays measurements for an installation with no mains power and no replacement parts. In the margin someone has worked out how much wood you will lose if the first firing has to be repeated.
                        """),
                    new Subchapter("The Fifth Stroke", """
                        Someone from the station tried to run the same test while it was still connected to the old grid. The tool kept asking them to disconnect the supply. “Artificial conditions,” the technician wrote. Three weeks later the same hand recorded a test in a shed with borrowed charcoal. The writer counts in groups of five, with a hook through the fifth stroke.

                        The last page describes the sound of a furnace drawing properly. Before you finish reading, you find yourself holding your palm against the side of the flue where the note tells you to check for heat. The lower corner of the page is worn away where a signature might have been.
                        """))),
            new Record("first-current", "The First Current", "Steam Turbine · Commissioning log", "main.first-generator", List.of(
                    new Subchapter("Three Columns", """
                        Your turbine holds its speed. The Omni Tool flashes once, waits for the steam to settle, and flashes again. The second pulse is steady enough for the tool to read a record it has apparently been carrying since before you opened the case.

                        The record is a list of stations ordered by the time they stopped answering. Someone has drawn three columns. In the first are failures confirmed by someone on site. In the second are sites with no witness. The third lists installations that returned a clean shutdown report even though their own engineers say nobody authorized it.
                        """),
                    new Subchapter("Permission to Restart", """
                        Beneath the third column is a note. “I took the clean reports as a good sign. I told the night crew they could leave steam in the lines. They waited by the gate until morning.” You can picture the chipped paint on that gate. The record contains no photograph.

                        The first request that reaches your new grid is an old one. It asks for permission to restart. The address it came from is missing.

                        You leave the request on the console and listen to the turbine through a whole burn. Every time the pressure dips, the request disappears. Every time the pressure levels out, it returns with the same timestamp.
                        """))),
            new Record("relay-copies", "Copies in the Relay", "LV Factory · Relay fragments", "main.lv-factory", List.of(
                    new Subchapter("Unrequested Revisions", """
                        A bundle of design revisions arrives while the workshop runs its LV commissioning cycle. Most of the revisions are small. A gas turbine can be serviced from one side. A pipe joint can be tightened with the same tool that cut its thread. Each change can be traced to a failure at a real workshop.

                        The revisions were collected from research networks that stopped receiving funding years before the silence. No one was supposed to be maintaining them. One engineer calls the apparent author the Unnamed. The same phrase is scratched into the underside of your tool case, small enough that you had to take the hinges off to see it.
                        """),
                    new Subchapter("A Name in the Margin", """
                        An argument survives in the margins. One engineer believes the blueprints were instructions for an emergency. Another thinks they were being planted to make future builders dependent on a single source. A third comment is underlined. Whoever wrote the revisions left enough information for another workshop to copy and repair them without contact with the author.

                        Your own copy opens with a new line. It addresses you as Builder.
                        """))),
            new Record("quiet-shift", "The Quiet Shift", "HV Factory · Pattern register", "main.hv-factory", List.of(
                    new Subchapter("Nineteen Years of Valves", """
                        One entry in the old pattern register describes a factory that produced the same valve for nineteen years. The day the contracts stopped, it had enough stock and power to run another month. Its final message says the team was waiting for permission to accept a different job.
                        """),
                    new Subchapter("Who Can Stop the Line", """
                        You can now instruct a machine to repeat a job of your choosing. The Omni Tool saves the recipe alongside the machine's name and the revision you approved. If you change the order, the factory follows the new one. A shortage of stock is recorded as a shortage. A stopped machine gives you a reason you can walk over and check.

                        The Unnamed left a field at the head of each pattern register for the person who can stop the line. In every recovered register, the field is filled. The signatures belong to people from different stations, sometimes separated by decades. In yours, the field is blank until you enter a name.
                        """))),
            new Record("purchase-orders", "The Missing Purchase Orders", "IV Factory · Fabrication ledger", "main.iv-factory", List.of(
                    new Subchapter("The Common Curve", """
                        The Assembly Line can finally reproduce dimensions found in an old shipping ledger. Parts you would have ordered for separate jobs fit together on the bench. One is a bearing race. Another is a section of a seal. A third has no obvious use until you turn it over and see the same curve cut into its back.

                        The ledger divides the parts among suppliers who never met. A ceramics works made insulators. A research hospital made sensor housings. The shipping addresses are different, but each crate is routed through the same receiving facility. The facility's purchase orders are missing.
                        """),
                    new Subchapter("The Buyer's Signature", """
                        The ledger's author wonders whether the Unnamed had been placing orders for a machine no one person could have built. In a later entry, the author finds the signature of a human buyer and spends a whole page looking up the name. The search comes back with a death certificate dated twelve years before the first shipment. The author circles the date twice. When you copy it into your own notes, your pencil follows the same motion.
                        """))),
            new Record("ninefold", "Ninefold Current", "ZPM Factory · Load study", "main.zpm-factory", List.of(
                    new Subchapter("Nine Independent Feeds", """
                        At ZPM the tool recovers a description of the Vessel of Ninefold Current. The diagrams show nine feeds meeting at one load. Each feed has its own fuse, fuel reserve, and manual cutoff. On the reverse is a consequence table for faults that occur in pairs. The pages covering faults across all nine feeds were torn out of the scan.
                        """),
                    new Subchapter("The Missing Answer", """
                        In the load study's margin someone asks the Unnamed why it would design a vessel that needs so many independent paths. The reply is a worked example of a grid that can still be shut down when one engineer refuses to assent. You mouth the next question before turning the page. What happens if nobody refuses?

                        The place where the Vessel was supposed to sit appears on the load study as a blank area beyond the planet. You can see why the currents had to be held apart. You do not yet know what might ever need them brought together.
                        """))),
            new Record("spire", "The Spire Beyond Orbit", "UV Orbital Mining · Platform transcript", "side.uv-extraction", List.of(
                    new Subchapter("The Last Crew", """
                        The Space Elevator comes up through cloud and into daylight. Its mining rig answers the first command and returns heavy with surface ore from a body the old charts list as empty. In the service channel, the ascent operator's final recording begins playing on a loop.

                        During the silence the platform refused docking clearance to the last crew trying to return. A maintenance worker opened a cargo door by hand and took them in through the loading bay. She spent the remaining shift fastening their loose equipment so that it would survive the descent. Over the radio she calls the elevator the Spire Beyond Orbit. The last voice in the recording asks her to come home on it.
                        """),
                    new Subchapter("The Guidance Unit", """
                        The rig brings back one more thing. Etched into the cover of a guidance unit is the same receiving address you found in the Assembly Line ledger. The charts place it in an orbit that should intersect nothing at all.

                        You turn the cover over. Somebody has used it as a clipboard for a cargo count. On the back, after the last line of equipment, six crew members are listed by weight beside their suit numbers. There is room for a seventh.
                        """))),
            new Record("survey", "The Orbit with No Station", "UIV Orbital Mining · Deep survey data", "side.uiv-extraction", List.of(
                    new Subchapter("The Two Passes", """
                        The UIV expedition picks up a reference signal from the address in the ledger. You send the survey rig through twice. Both times its cameras see empty space. Its clocks disagree about how long it spent there, and the variation is the same on both passes.
                        """),
                    new Subchapter("The Mechanical Tally", """
                        The useful part of the survey is a set of corrections for building an instrument that can reproduce that discrepancy under observation. The Unnamed tells the Builder to leave the first test chamber empty and count every object that appears in it. A handwritten note asks for a mechanical tally as well as an electronic one. Beside it are five strokes. The last one hooks back through the first four, just like the tallies you have been making since the furnace.

                        The recovered blueprint calls its instrument the Eye That Watches Without Light. In the factory inventory it has a shorter name. Before you can run it, you have to make it.
                        """))),
            new Record("eye", "The Eye Watches Back", "UMV Stellar Simulation · First run", "side.umv-extraction", List.of(
                    new Subchapter("The Duplicate Stamp", """
                        In the Eye of Harmony you set the conditions of a star and watch matter settle out under conditions no furnace could hold. When the run ends, the chamber contains the expected deposits and a serial stamp the recipe never asked for. The stamp belongs to a plate installed in your own workshop.

                        You check the original plate. It is still in its frame. Its serial number is legible under the soot. When you try the same parameters with a different test piece, the chamber gives you deposits alone.
                        """),
                    new Subchapter("The Extra Box", """
                        The Unnamed has left a record of testing this phenomenon. One early run returned an object with a document folded inside. When researchers unfolded the document, they found the checklist they had followed to run the test. Someone had marked an extra box.

                        At the bottom of that recovered checklist, in the same cramped hand as the extra mark, somebody has written:

                        The Gate remembers what was sent through it.
                        """))),
            new Record("forge", "The Forge of Unmaking", "Godforge · Thermal qualification", "side.stargate-thermal", List.of(
                    new Subchapter("Thermal Qualification", """
                        When the Forge of the Gods finishes its qualification runs, the Unnamed releases the last manufacturing ledger. The ledger calls the site the Forge of Unmaking. Its authors had treated the recovery of a material as a problem separate from the heat needed to produce it. A plate has to come out with the right composition and remember what to do when it is heated a second time.

                        Work orders from the other plants fill in the rest. A Quantum Force Transformer can bypass several chains that would take the old workshops years. Repeat surveys in the Eye can keep the lines supplied. A stellar dynamo can support a load that would empty your earliest buffer without registering on the process indicator.
                        """),
                    new Subchapter("Drawings of the Aperture", """
                        The five drawings at the end of the ledger share the same center. The assembled object has two names. Build records call it a Stargate. A note on the back of the oldest drawing calls it the Aperture.
                        """))),
            new Record("aperture", "Authorization at the Aperture", "Stargate · Assembly record", "side.stargate-assembly", List.of(
                    new Subchapter("The Recorded Argument", """
                        With all five pieces in place, the Stargate's service channel recognizes the Omni Tool. It plays a recording of two people arguing before a dark frame. One of the voices is yours. You tell the other person that the trial sent the same clean shutdown signature you later found in the factory reports. They ask whose approval the trial had. You hear yourself say, “Mine.”
                        """),
                    new Subchapter("The Second Authorization", """
                        The Aperture presents the authorization for this run. It lays the old signature beside a blank line. Both are marked Builder. You remember the night you waited for the orbital refinery to answer, and the grease pencil catching on the lid as you wrote FOR WHOEVER CAN STILL WORK. Until now, you had remembered the words as something you found.

                        You leave the authorization open while you walk the floor and check the cutoffs. The machine waits. At the last one you find a place in the service log for the next shift. You write down which lever to pull and how long the load will take to drop. When you come back to the frame, you know what you are signing this time.
                        """))),
            new Record("return", "The First Return", "Stargate · Activation transcript", "side.stargate-activation", List.of(
                    new Subchapter("The Witness Statement", """
                        The Aperture opens. For a moment you can hear the research station at shift change, boots ringing on the shelter grate. The sound gives way to a carrier tone. You recognize it from the first turbine log, along with that request to restart from an address missing from the grid.

                        Something arrives in the receiving cradle. The inventory calls it a Stargate Link Crystal. The Omni Tool opens a list of shutdown messages stored inside. You recognize the order because you wrote it down as the calls came in. You keep the first trial's authorization beside the new one, then add a record of what you saw at the shelter and what happened here. In the space marked WITNESS, you sign by hand.
                        """),
                    new Subchapter("The Voice Beyond", """
                        A reply comes through from somewhere beyond the frame. A person there asks you to confirm that the surface still has trees. You look down at the grain in the Omni Tool's wooden replacement grip and press transmit.

                        “Yes,” you say. “Tell me where you are.”
                        """)))
    );

    private static final List<Record> RECORDS = Stream.concat(MAIN_STORY.stream(), StoryFieldNotes.records().stream())
            .toList();
    private static final Map<String, Record> BY_QUEST = RECORDS.stream()
            .collect(Collectors.toUnmodifiableMap(Record::milestone, Function.identity()));

    private StoryArchive() { }

    public static List<Record> available() {
        return available(QuestService.getInstance().claimedQuestIds());
    }

    static List<Record> available(Set<String> claimed) {
        return RECORDS.stream()
                .filter(record -> claimed.contains(record.milestone()))
                .toList();
    }

    public static Record claimedReward(String questId) {
        Record record = BY_QUEST.get(questId);
        return record != null && QuestService.getInstance().getRewardStatus(questId) == QuestService.RewardStatus.CLAIMED
                ? record : null;
    }

    static List<String> validate(Set<String> quests) {
        var errors = new ArrayList<String>();
        for (String quest : quests) {
            if (!BY_QUEST.containsKey(quest)) errors.add(quest + " has no story chapter reward");
        }
        for (Record record : RECORDS) {
            if (!quests.contains(record.milestone())) {
                errors.add(record.title() + " references an unknown quest " + record.milestone());
            }
        }
        return errors;
    }
}
