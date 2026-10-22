import { spawn } from 'child_process';
import path from 'path';
import { fileURLToPath } from 'url';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

function runScript(scriptName) {
  return new Promise((resolve, reject) => {
    const child = spawn('node', [path.join(__dirname, scriptName)], {
      stdio: 'inherit',
      env: process.env,
    });

    child.on('close', (code) => {
      if (code === 0) {
        resolve();
      } else {
        reject(new Error(`Script ${scriptName} exited with code ${code}`));
      }
    });
  });
}

async function main() {
  console.log('>>> RUNNING SUITE 0: DATABASE MIGRATIONS (FRESH & UPGRADE REPEATABILITY) <<<');
  await runScript('test_migration_fresh_and_upgrade.js');

  console.log('\n>>> RUNNING SUITE 1: PHASES 1-5 (FOUNDATION, DATABASE, AUTH, USERS, CIRCLES) <<<');
  await runScript('test_all_phases.js');

  console.log('\n>>> RUNNING SUITE 2: PHASES 6-10 (AUTHORIZATION, LOCATION, WEBSOCKET, HISTORY, PLACES) <<<');
  await runScript('test_phases_6_to_10.js');

  console.log('\n>>> RUNNING SUITE 3: PHASES 11-15 (GEOFENCING, TRIPS, TELEMETRY, DRIVING EVENTS, SAFETY SCORE) <<<');
  await runScript('test_phases_11_to_15.js');

  console.log('\n>>> RUNNING SUITE 4: PHASES 16-20 (ACCIDENTS, SOS, EMERGENCIES, NOTIFICATIONS, OFFLINE SYNC) <<<');
  await runScript('test_phases_16_to_20.js');

  console.log('\n>>> RUNNING SUITE 5: SAVED PLACE VISITS & DURATION TRACKING <<<');
  await runScript('test_place_visits.js');

  console.log('\n>>> RUNNING SUITE 6: MEMBER IDS, JOIN CODES & REQUEST APPROVALS <<<');
  await runScript('test_member_id_join_code.mjs');

  console.log('\n>>> RUNNING SUITE 7: WEEKLY REPORTS & USER PROFILE PREFERENCES <<<');
  await runScript('test_weekly_report_and_profile.js');

  console.log('\n>>> RUNNING SUITE 8: FULL REAL-TIME MULTI-USER SYSTEM E2E <<<');
  await runScript('test_e2e_full_system.js');

  console.log('\n>>> RUNNING SUITE 9: TRACKING SESSIONS, ACTIVITY TIMELINE & DURATIONS <<<');
  await runScript('test_tracking_sessions_and_timeline.js');

  console.log('\n>>> RUNNING SUITE 10: IMPACT, DROP, CRASH & DAMAGE DETECTION (PHASE 14) <<<');
  await runScript('test_impact_detection.js');

  console.log('\n======================================================');
  console.log('✅ ALL TEST SUITES (SUITES 0-10) COMPLETED SUCCESSFULLY!');
  console.log('======================================================');
}

main().catch((err) => {
  console.error('\n❌ TEST RUNNER FAILURE:', err.message);
  process.exit(1);
});
