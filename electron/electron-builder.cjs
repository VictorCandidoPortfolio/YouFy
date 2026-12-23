const { join, resolve } = require('node:path');

const stage = process.env.YOUFY_PACKAGE_STAGE;
if (!stage) throw new Error('Execute scripts/build-installer.ps1 para preparar o pacote.');
const project = resolve(__dirname, '..');

module.exports = {
  appId: 'io.youfy.desktop',
  productName: 'YouFy',
  electronVersion: require('./package.json').devDependencies.electron,
  electronDist: join(project, 'node_modules', 'electron', 'dist'),
  directories: { app: join(stage, 'app'), output: join(project, 'dist') },
  asar: true,
  npmRebuild: false,
  compression: process.env.YOUFY_PACKAGE_FIXTURE === '1' ? 'store' : 'normal',
  files: ['main/**/*', 'preload/**/*', 'renderer/**/*', 'package.json'],
  extraResources: [{ from: join(stage, 'resources'), to: '.', filter: ['**/*'] }],
  win: { target: [{ target: 'nsis', arch: ['x64'] }], signAndEditExecutable: false },
  nsis: {
    artifactName: 'YouFy-Setup-${version}-${arch}.${ext}',
    oneClick: false,
    perMachine: false,
    allowToChangeInstallationDirectory: true,
    deleteAppDataOnUninstall: false,
    runAfterFinish: false,
    createDesktopShortcut: false,
    differentialPackage: false,
  },
  publish: null,
};
