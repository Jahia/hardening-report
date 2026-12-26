module.exports = {
    root: true,
    extends: ['@jahia/eslint-config'],
    parserOptions: {
        requireConfigFile: false,
        babelOptions: {
            presets: ['@babel/preset-react']
        }
    },
    rules: {
        // The components of the screen are private to their file, and the module has no TypeScript.
        'react/prop-types': 'off'
    }
};
