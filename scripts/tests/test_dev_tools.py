import importlib.util, json, os, pathlib, shutil, signal, socket, subprocess, tempfile, unittest
from unittest.mock import patch
ROOT=pathlib.Path(__file__).resolve().parents[2]
def module(name,file):
 spec=importlib.util.spec_from_file_location(name,ROOT/file);result=importlib.util.module_from_spec(spec);spec.loader.exec_module(result);return result
process=module('dev_process','scripts/dev-process.py')
smoke=module('smoke','scripts/smoke-test.py')
simulator=module('gps_simulator','tools/gps-simulator/simulate.py')

class ProcessOwnershipTest(unittest.TestCase):
 def setUp(self):
  self.tmp=tempfile.TemporaryDirectory();self.previous=process.ROOT;process.ROOT=pathlib.Path(self.tmp.name)
 def tearDown(self):
  for p in (process.ROOT/'.pids').glob('*.json'):process.stop(p.stem)
  process.ROOT=self.previous;self.tmp.cleanup()
 def test_stops_only_a_verified_owned_group(self):
  child=process.start('owned',process.ROOT,[os.sys.executable,'-c','import time;time.sleep(90)'])
  record=process.read('owned');self.assertTrue(process.status('owned'));process.stop('owned');self.assertIsNone(process.stamp(record['pid']));child.wait(timeout=5)
 def test_reused_pid_record_never_signals_unrelated_process(self):
  child=subprocess.Popen([os.sys.executable,'-c','import time;time.sleep(90)'],cwd=process.ROOT,start_new_session=True)
  try:
   (process.ROOT/'.pids').mkdir();wrong=dict(process.stamp(child.pid),start='not-the-start-tick')
   process.path('stale').write_text(json.dumps({'root':str(process.ROOT),'pid':child.pid,'stamp':wrong}))
   process.stop('stale');self.assertIsNone(child.poll());self.assertFalse(process.path('stale').exists())
  finally:child.terminate();child.wait(timeout=5)
 def test_foreign_root_record_never_signals_process(self):
  child=subprocess.Popen([os.sys.executable,'-c','import time;time.sleep(90)'],start_new_session=True)
  try:
   (process.ROOT/'.pids').mkdir();process.path('foreign').write_text(json.dumps({'root':'/another-project','pid':child.pid,'stamp':process.stamp(child.pid)}))
   process.stop('foreign');self.assertIsNone(child.poll())
  finally:child.terminate();child.wait(timeout=5)
 def test_busy_port_is_rejected_without_adopting_its_server(self):
  with socket.socket() as listener:
   listener.bind(('127.0.0.1',0));listener.listen();port=listener.getsockname()[1]
   with self.assertRaises(OSError):process.port_free(port)
   self.assertTrue(listener.fileno()>0)
 def test_legacy_pid_file_cannot_select_a_process(self):
  (process.ROOT/'.pids').mkdir();(process.ROOT/'.pids/legacy.pid').write_text(str(os.getpid()))
  self.assertIsNone(process.read('legacy'));process.stop('legacy');self.assertTrue((process.ROOT/'.pids/legacy.pid').exists())

class LauncherPreflightTest(unittest.TestCase):
 def test_busy_service_port_fails_before_compose_or_launch(self):
  with tempfile.TemporaryDirectory() as directory, socket.socket() as listener:
   listener.bind(('127.0.0.1',0));listener.listen()
   project=pathlib.Path(directory)/'project'
   (project/'scripts/lib').mkdir(parents=True)
   for relative in ['scripts/dev-start.sh','scripts/dev-process.py','scripts/chat-env.sh','scripts/lib/dev-env.sh']:
    shutil.copy2(ROOT/relative,project/relative)
   config=pathlib.Path(directory)/'env'
   config.write_text('MYSQL_PASSWORD=synthetic-only\nEUREKA_START_LOCAL=false\nIDENTITY_PORT='+str(listener.getsockname()[1])+'\n')
   before=list((project/'.pids').glob('*.json'))
   result=subprocess.run(['bash','scripts/dev-start.sh'],cwd=project,env=dict(os.environ,CCADRO_ENV_FILE=str(config)),capture_output=True,text=True)
   self.assertNotEqual(result.returncode,0)
   self.assertIn('refusing to adopt or stop',result.stderr)
   self.assertEqual(list((project/'.pids').glob('*.json')),before)
   self.assertGreater(listener.fileno(),0)

class SmokeTruthTest(unittest.TestCase):
 def test_migration_version_tracks_source_instead_of_fixed_smoke_version(self):
  with tempfile.TemporaryDirectory() as directory:
   root=pathlib.Path(directory);migrations=root/'backend/db/mysql';migrations.mkdir(parents=True)
   (migrations/'V011__old.sql').touch();(migrations/'V012__cod.sql').touch()
   with patch.object(smoke,'ROOT',root):self.assertEqual(smoke.latest_migration_version(),12)
 def test_migration_check_rejects_older_or_newer_database(self):
  expected=smoke.latest_migration_version()
  for actual in [expected-1,expected,expected+1]:
   def output(command,**kwargs):
    return str(actual) if command[-1].startswith('SELECT version') else self.output(command,**kwargs)
   with patch.object(smoke.subprocess,'check_output',side_effect=output),patch.object(smoke,'fetch',return_value=(200,{})):
    checks=smoke.smoke('http://127.0.0.1:1','http://127.0.0.1:1','token')
   self.assertEqual(next(c['passed'] for c in checks if c['check']=='MySQL migrations match source'),actual==expected)

 def output(self,command,**kwargs):
  if command[-1].startswith('SELECT version'):return str(smoke.latest_migration_version())
  if command[-1].startswith('SELECT ST_Length'):return '1555.448'
  return 'PONG'
 def test_offline_backend_is_failure_not_skip(self):
  with patch.object(smoke.subprocess,'check_output',side_effect=self.output),patch.object(smoke,'fetch',side_effect=OSError('offline')):
   checks=smoke.smoke('http://127.0.0.1:1','http://127.0.0.1:1','token')
  self.assertFalse(all(c['passed'] for c in checks));self.assertFalse(next(c['passed'] for c in checks if c['check']=='Gateway routes to Identity'))
 def test_missing_authenticated_session_is_explicit_failure(self):
  with patch.object(smoke.subprocess,'check_output',side_effect=self.output),patch.object(smoke,'fetch',return_value=(200,{})):
   checks=smoke.smoke('http://127.0.0.1:1','http://127.0.0.1:1',None)
  self.assertFalse(next(c['passed'] for c in checks if c['check']=='Authenticated API read'))

class SimulatorTruthTest(unittest.TestCase):
 def test_missing_live_configuration_does_not_generate_fake_success(self):
  with patch.dict(os.environ,{},clear=True):
   with self.assertRaises(ValueError):simulator.run_simulation()
 def test_dry_run_never_sends_data(self):
  with patch.object(simulator,'post_telemetry') as post:
   self.assertEqual(simulator.run_simulation('normal',True),0);post.assert_not_called()
 def test_rejected_telemetry_returns_failure(self):
  with patch.dict(os.environ,{'SIM_TOKEN':'synthetic-token'}),patch.object(simulator,'TRIP_ID','synthetic-trip'),patch.object(simulator,'VEHICLE_ID','synthetic-vehicle'),patch.object(simulator,'post_telemetry',return_value=(False,'denied')),patch.object(simulator.time,'sleep'):
   self.assertEqual(simulator.run_simulation('normal'),1)
if __name__=='__main__':unittest.main()
