'use strict';

const assert = require('node:assert/strict');
const { createHash } = require('node:crypto');
const { mkdtempSync, rmSync } = require('node:fs');
const https = require('node:https');
const { tmpdir } = require('node:os');
const { join } = require('node:path');
const { PassThrough } = require('node:stream');
const test = require('node:test');
const { runGit } = require('./sync-atomgit-tag');
const { planPush, pushChanges, readRefs, releasesForRun, syncRelease } = require('./sync-gitee');

const sha = 'a'.repeat(40);
const refs = `${'b'.repeat(40)}\trefs/tags/V1\n${sha}\trefs/tags/V1^{}`;
const digest = 'sha256:' + createHash('sha256').update('apk').digest('hex');
const asset = { id: 1, name: 'Monica.APK', size: 3, state: 'uploaded', digest };
const release = { tag_name: 'V1', name: 'Monica', body: '说明\r\nNotes', prerelease: false, assets: [asset] };

test('fast-forwards branches, moves only preview, preserves extra refs and rejects concurrent changes', async t => {
  const root = mkdtempSync(join(tmpdir(), 'gitee-test-'));
  t.after(() => rmSync(root, { recursive: true, force: true }));
  const source = join(root, 'source');
  const target = join(root, 'target.git');
  await runGit(['init', '-b', 'main', source]);
  await runGit(['init', '--bare', target]);
  const git = (...args) => runGit(['-c', 'user.name=Fixture', '-c', 'user.email=test@example.invalid', ...args], { cwd: source });
  await git('commit', '--allow-empty', '-m', 'first');
  await git('push', target, 'main', 'HEAD:refs/heads/extra', 'HEAD:refs/tags/preview');
  await git('commit', '--allow-empty', '-m', 'next');
  await git('tag', '-a', 'V1', '-m', 'release');
  await git('tag', '-a', 'preview', '-m', 'preview');
  const upstream = await readRefs(source);
  const changes = planPush(upstream, await readRefs(target));
  assert.equal(changes.length, 3);
  await pushChanges(changes, '', source, target);
  const mirrored = await readRefs(target);
  assert.deepEqual(planPush(upstream, mirrored), []);
  assert.match(mirrored, /refs\/heads\/extra/);
  assert.throws(() => planPush(upstream, `${sha}\trefs/tags/V1`), /tag conflict/);
  await git('push', target, '+HEAD:refs/tags/preview');
  await assert.rejects(pushChanges(changes, '', source, target), /rejected/);
  await git('reset', '--soft', 'HEAD~1');
  const rewind = planPush(await readRefs(source), await readRefs(target));
  await assert.rejects(pushChanges(rewind, '', source, target), /rejected/);
  assert.equal(await runGit(['rev-parse', 'main'], { cwd: target }), await git('rev-parse', 'V1^{}'));
});

test('preflight, partial upload retry, idempotent rerun and metadata edits', async t => {
  let remote = null;
  const files = [];
  const writes = [];
  t.mock.method(global, 'fetch', async (url, { method, body, headers }) => {
    assert.ok(!url.includes('fake-token'));
    if (url.includes('api.github.com')) {
      assert.equal(headers.Accept, 'application/octet-stream');
      return new Response('apk');
    }
    if (method === 'GET') return Response.json(url.includes('attach_files') ? files : remote);
    assert.equal(body.get('access_token'), 'fake-token');
    writes.push(method);
    if (method === 'POST') assert.equal(body.get('target_commitish'), sha);
    remote = { id: 42, tag_name: body.get('tag_name'), name: body.get('name'), body: body.get('body'),
      prerelease: body.get('prerelease') === 'true' };
    return Response.json(remote);
  });
  t.mock.method(https, 'request', (url, options, callback) => {
    assert.equal(url, 'https://gitee.com/api/v5/repos/takagikuyomi/Monica/releases/42/attach_files');
    const req = new PassThrough();
    req.setTimeout = ms => assert.equal(ms, 180000);
    const chunks = [];
    req.on('data', chunk => chunks.push(chunk));
    req.on('end', async () => {
      const bytes = Buffer.concat(chunks);
      assert.equal(options.headers['Content-Length'], bytes.length);
      const form = await new Response(bytes, { headers: options.headers }).formData();
      assert.equal(form.get('access_token'), 'fake-token');
      const file = form.get('file');
      assert.equal(await file.text(), 'apk');
      writes.push(options.method);
      if (writes.length === 2) return callback({ statusCode: 403, resume() {} });
      if (writes.length === 3) return callback({ statusCode: 503, resume() {} });
      files.push({ name: file.name, size: file.size });
      // Gitee persisted the attachment but the connection dropped before the reply.
      req.emit('error', Object.assign(new Error('fake-token'), { code: 'ECONNRESET' }));
    });
    return req;
  });
  await syncRelease(release, refs, '', '');
  assert.deepEqual(writes, []);
  const sync = data => syncRelease(data, refs, refs, 'fake-token');
  await assert.rejects(sync(release), /403/);
  await sync(release);
  await sync(release);
  assert.deepEqual(writes, ['POST', 'POST', 'POST', 'POST']);
  await sync({ ...release, body: 'edited', prerelease: true });
  assert.equal(remote.prerelease, true);
  assert.equal(writes.at(-1), 'PATCH');
  files[0].size = 1;
  await assert.rejects(sync({ ...release, body: 'edited', prerelease: true }), /size conflict/);
});

test('rejects mismatched tags, drafts, incomplete downloads and wrong digests before upload', async t => {
  const sync = data => syncRelease(data, refs, refs, 'fake-token');
  await assert.rejects(syncRelease(release, refs, '', 'fake-token'), /Unverified/);
  await assert.rejects(sync({ ...release, draft: true }), /not ready/);
  await assert.rejects(sync({ ...release, assets: [] }), /not ready/);
  t.mock.method(global, 'fetch', async (url, { method }) => {
    assert.equal(method, 'GET');
    if (url.includes('attach_files')) return Response.json([]);
    if (url.includes('api.github.com')) return new Response('bad');
    return Response.json({ ...release, id: 42 });
  });
  await assert.rejects(sync(release), /Digest mismatch/);
  await assert.rejects(sync({ ...release, assets: [{ ...asset, size: 9 }] }), /Incomplete download/);
});

test('a preview build uses its rolling tag and refuses release notes for a different commit', async t => {
  const rolling = `${sha}\trefs/tags/preview`;
  t.mock.method(global, 'fetch', async url => {
    assert.ok(url.endsWith('/tags/preview'));
    return Response.json({ ...release, tag_name: 'preview', prerelease: true });
  });
  const [current] = await releasesForRun('workflow_run');
  await assert.rejects(syncRelease(current, rolling, rolling, 'fake-token'), /does not match/);
});

test('backfill uses the Gitee catalog even when every release is missing', async t => {
  const fetch = t.mock.method(global, 'fetch', async () => assert.fail('unexpected per-tag lookup'));
  await syncRelease(release, refs, '', '', new Map());
  assert.equal(fetch.mock.callCount(), 0);
});

test('manual backfill paginates, omits drafts and processes oldest first', async t => {
  t.mock.method(global, 'fetch', async url => {
    if (url.endsWith('&page=1')) return Response.json(Array(100).fill(release));
    assert.match(url, /&page=2$/);
    return Response.json([{ draft: true }, { tag_name: 'oldest' }]);
  });
  const all = await releasesForRun('workflow_dispatch', '*');
  assert.equal(all.length, 101);
  assert.equal(all[0].tag_name, 'oldest');
});
