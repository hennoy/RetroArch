package com.retroarch.browser.preferences.util;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import android.annotation.TargetApi;
import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Build;
import android.preference.PreferenceManager;
import android.content.pm.PackageManager.NameNotFoundException;
import android.util.Log;

/**
 * Utility class for retrieving, saving, or loading preferences.
 */
public final class UserPreferences
{
	// Logging tag.
	private static final String TAG = "UserPreferences";
	private static final String CHINESE_FALLBACK_FONT_ASSET =
			"pkg/chinese-fallback-font.ttf";
	private static final String BUNDLED_OVERLAY_ASSET = "overlays";
	private static final String[][] BUNDLED_CORES = {
			{"cores/fbneo_libretro_android.so.zip", "fbneo_libretro_android.so",
					"info/fbneo_libretro.info"},
			{"cores/fceumm_libretro_android.so.zip", "fceumm_libretro_android.so",
					"info/fceumm_libretro.info"},
			{"cores/mame2003_plus_libretro_android.so.zip",
					"mame2003_plus_libretro_android.so", "info/mame2003_plus_libretro.info"},
			{"cores/mame2010_libretro_android.so.zip", "mame2010_libretro_android.so",
					"info/mame2010_libretro.info"},
			{"cores/nestopia_libretro_android.so.zip", "nestopia_libretro_android.so",
					"info/nestopia_libretro.info"},
			{"cores/quicknes_libretro_android.so.zip", "quicknes_libretro_android.so",
					"info/quicknes_libretro.info"},
			{"cores/snes9x_libretro_android.so.zip", "snes9x_libretro_android.so",
					"info/snes9x_libretro.info"},
			{"cores/snes9x2005_libretro_android.so.zip", "snes9x2005_libretro_android.so",
					"info/snes9x2005_libretro.info"},
			{"cores/snes9x2010_libretro_android.so.zip", "snes9x2010_libretro_android.so",
					"info/snes9x2010_libretro.info"}
	};

	// Disallow explicit instantiation.
	private UserPreferences()
	{
	}

	/**
	 * Retrieves the path to the default location of the libretro config.
	 * 
	 * @param ctx the current {@link Context}
	 * 
	 * @return the path to the default location of the libretro config.
	 */
	public static String getDefaultConfigPath(Context ctx)
	{
		// Internal/External storage dirs.
		final String internal = ctx.getFilesDir().getAbsolutePath();
		String external = null;

		// Get the App's external storage folder
		final String state = android.os.Environment.getExternalStorageState();
		if (android.os.Environment.MEDIA_MOUNTED.equals(state)) {
			File extsd = ctx.getExternalFilesDir(null);
			external = extsd.getAbsolutePath();
		}

		// Native library directory and data directory for this front-end.
		final String dataDir = ctx.getApplicationInfo().dataDir;
		final String coreDir = dataDir + "/cores/";

		// Get libretro name and path
		final SharedPreferences prefs = getPreferences(ctx);
		final String libretro_path = prefs.getString("libretro_path", coreDir);

		// Check if global config is being used. Return true upon failure.
		final boolean globalConfigEnabled = prefs.getBoolean("global_config_enable", true);

		String append_path;
		// If we aren't using the global config.
		if (!globalConfigEnabled && !libretro_path.equals(coreDir))
		{
			String sanitized_name = sanitizeLibretroPath(libretro_path);
			append_path = File.separator + sanitized_name + ".cfg";
		}
		else // Using global config.
		{
			append_path = File.separator + "retroarch.cfg";
		}

		if (external != null)
		{
			String confPath = external + append_path;
			if (new File(confPath).exists())
				return confPath;
		}
		else if (internal != null)
		{
			String confPath = internal + append_path;
			if (new File(confPath).exists())
				return confPath;
		}
		else
		{
			String confPath = "/mnt/extsd" + append_path;
			if (new File(confPath).exists())
				return confPath;
		}

		// Config file does not exist. Create empty one.

		// emergency fallback
		String new_path = "/mnt/sd" + append_path;

		if (external != null)
			new_path = external + append_path;
		else if (internal != null)
			new_path = internal + append_path;
		else if (dataDir != null)
			new_path = dataDir + append_path;

		try {
			new File(new_path).createNewFile();
		}
		catch (IOException e)
		{
			Log.e(TAG, "Failed to create config file to: " + new_path);
		}
		return new_path;
	}

	/**
	 * Updates the libretro configuration file
	 * with new values if version has changed.
	 * 
	 * @param ctx the current {@link Context}.
	 */
	public static void updateConfigFile(Context ctx)
	{
		String path = getDefaultConfigPath(ctx);
		ConfigFile config = new ConfigFile(path);

		final String dataDir = ctx.getApplicationInfo().dataDir;
		final String coreDir = dataDir + "/cores/";
		final String dstPath	= dataDir;
		final String dstPathSubdir = "assets";

		final SharedPreferences prefs = getPreferences(ctx);

		config.setString("libretro_directory", coreDir);

		int samplingRate = getOptimalSamplingRate(ctx);
		if (samplingRate != -1) {
			config.setInt("audio_out_rate", samplingRate);
		}

		try
		{
			int version      = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0).versionCode;
			int last_version = config.keyExists("bundle_assets_extract_last_version") ?
					config.getInt("bundle_assets_extract_last_version") : 0;
			boolean packageChanged = version != last_version;
			File chineseFallbackFont = new File(dstPath + File.separator
					+ dstPathSubdir + File.separator + CHINESE_FALLBACK_FONT_ASSET);

			if (packageChanged || !chineseFallbackFont.isFile()
					|| chineseFallbackFont.length() == 0)
				copyBundledAsset(ctx, CHINESE_FALLBACK_FONT_ASSET, chineseFallbackFont);

			installBundledCores(ctx, dataDir, packageChanged);
			copyBundledAssetTree(ctx, BUNDLED_OVERLAY_ASSET,
					new File(dataDir, BUNDLED_OVERLAY_ASSET), packageChanged);

			if (!packageChanged)
				return;

			config.setString("bundle_assets_src_path", ctx.getApplicationInfo().sourceDir);
			config.setString("bundle_assets_dst_path", dstPath);
			config.setString("bundle_assets_dst_path_subdir", dstPathSubdir);
			config.setInt("bundle_assets_extract_version_current", version);
		}
		catch (NameNotFoundException ignored)
		{
		}

		// Refactor this entire mess and make this usable for per-core config
		if (Build.VERSION.SDK_INT >= 17 && prefs.getBoolean("audio_latency_auto", true))
		{
			int bufferSize = getLowLatencyBufferSize(ctx);
			if (bufferSize != -1) {
				config.setInt("audio_block_frames", bufferSize);
			}
		}

		try
		{
			Log.i(TAG, "Writing config to: " + path);
			Log.i(TAG, "dst dir is: " + dstPath);
			Log.i(TAG, "dst subdir is: " + dstPathSubdir);
			config.write(path);
		}
		catch (IOException e)
		{
			Log.e(TAG, "Failed to save config file to: " + path);
		}
	}

	private static void installBundledCores(Context ctx, String dataDir,
			boolean packageChanged)
	{
		File coreDir = new File(dataDir, "cores");
		File infoDir = new File(dataDir, "info");

		for (String[] bundledCore : BUNDLED_CORES)
		{
			String archiveAssetPath = bundledCore[0];
			String coreFileName = bundledCore[1];
			String infoAssetPath = bundledCore[2];
			File coreDestination = new File(coreDir, coreFileName);
			File infoDestination = new File(infoDir, new File(infoAssetPath).getName());

			if (packageChanged || !coreDestination.isFile()
					|| coreDestination.length() == 0)
				extractBundledCore(ctx, archiveAssetPath, coreFileName, coreDestination);

			if (packageChanged || !infoDestination.isFile()
					|| infoDestination.length() == 0)
				copyBundledAsset(ctx, infoAssetPath, infoDestination);
		}
	}

	private static void extractBundledCore(Context ctx, String archiveAssetPath,
			String expectedEntryName, File destination)
	{
		File parent = destination.getParentFile();
		if (parent == null || (!parent.isDirectory() && !parent.mkdirs()))
		{
			Log.e(TAG, "Failed to create bundled core directory: " + parent);
			return;
		}

		File temporary = new File(destination.getPath() + ".tmp");
		if (temporary.exists() && !temporary.delete())
		{
			Log.e(TAG, "Failed to remove temporary bundled core: " + temporary);
			return;
		}

		boolean extracted = false;
		try (ZipInputStream archive = new ZipInputStream(
				ctx.getAssets().open(archiveAssetPath)))
		{
			ZipEntry entry;
			while ((entry = archive.getNextEntry()) != null)
			{
				String entryName = entry.getName();
				String baseName = new File(entryName).getName();
				if (entry.isDirectory() || !entryName.equals(expectedEntryName)
						|| !baseName.equals(expectedEntryName) || extracted)
					throw new IOException("Unexpected bundled core entry: " + entryName);

				try (FileOutputStream output = new FileOutputStream(temporary))
				{
					byte[] buffer = new byte[8192];
					int count;
					while ((count = archive.read(buffer)) != -1)
						output.write(buffer, 0, count);
					output.getFD().sync();
				}

				extracted = true;
				archive.closeEntry();
			}

			if (!extracted || temporary.length() == 0)
				throw new IOException("Bundled core archive is empty: " + archiveAssetPath);

			if (!temporary.renameTo(destination))
			{
				if (destination.exists() && !destination.delete())
					throw new IOException("Failed to replace bundled core: " + destination);
				if (!temporary.renameTo(destination))
					throw new IOException("Failed to install bundled core: " + destination);
			}

			destination.setReadable(true, true);
			destination.setExecutable(true, true);
			Log.i(TAG, "Extracted bundled core to: " + destination);
		}
		catch (IOException e)
		{
			if (temporary.exists() && !temporary.delete())
				Log.w(TAG, "Failed to remove partial bundled core: " + temporary);
			Log.e(TAG, "Failed to extract bundled core " + archiveAssetPath
					+ " to " + destination, e);
		}
	}

	private static void copyBundledAsset(Context ctx, String assetPath, File destination)
	{
		File parent = destination.getParentFile();
		if (parent == null || (!parent.isDirectory() && !parent.mkdirs()))
		{
			Log.e(TAG, "Failed to create bundled asset directory: " + parent);
			return;
		}

		try (InputStream input = ctx.getAssets().open(assetPath);
				FileOutputStream output = new FileOutputStream(destination))
		{
			byte[] buffer = new byte[8192];
			int count;
			while ((count = input.read(buffer)) != -1)
				output.write(buffer, 0, count);
			output.getFD().sync();
			Log.i(TAG, "Copied bundled asset to: " + destination);
		}
		catch (IOException e)
		{
			Log.e(TAG, "Failed to copy bundled asset " + assetPath
					+ " to " + destination, e);
		}
	}

	private static void copyBundledAssetTree(Context ctx, String assetPath,
			File destination, boolean packageChanged)
	{
		try
		{
			String[] children = ctx.getAssets().list(assetPath);
			if (children == null || children.length == 0)
			{
				if (packageChanged || !destination.isFile()
						|| destination.length() == 0)
					copyBundledAsset(ctx, assetPath, destination);
				return;
			}

			if (!destination.isDirectory() && !destination.mkdirs())
			{
				Log.e(TAG, "Failed to create bundled asset tree directory: "
						+ destination);
				return;
			}

			for (String child : children)
			{
				if (child.equals(".") || child.equals("..")
						|| child.indexOf('/') >= 0 || child.indexOf('\\') >= 0)
				{
					Log.e(TAG, "Rejected bundled asset tree child: " + child);
					continue;
				}

				copyBundledAssetTree(ctx, assetPath + "/" + child,
						new File(destination, child), packageChanged);
			}
		}
		catch (IOException e)
		{
			Log.e(TAG, "Failed to enumerate bundled asset tree: " + assetPath, e);
		}
	}

	private static void readbackString(ConfigFile cfg, SharedPreferences.Editor edit, String key)
	{
		if (cfg.keyExists(key))
			edit.putString(key, cfg.getString(key));
		else
			edit.remove(key);
	}

	private static void readbackBool(ConfigFile cfg, SharedPreferences.Editor edit, String key)
	{
		if (cfg.keyExists(key))
			edit.putBoolean(key, cfg.getBoolean(key));
		else
			edit.remove(key);
	}

	private static void readbackDouble(ConfigFile cfg, SharedPreferences.Editor edit, String key)
	{
		if (cfg.keyExists(key))
			edit.putFloat(key, (float)cfg.getDouble(key));
		else
			edit.remove(key);
	}

	/*
	private static void readbackFloat(ConfigFile cfg, SharedPreferences.Editor edit, String key)
	{
		if (cfg.keyExists(key))
			edit.putFloat(key, cfg.getFloat(key));
		else
			edit.remove(key);
	}
	*/

	/**
	private static void readbackInt(ConfigFile cfg, SharedPreferences.Editor edit, String key)
	{
		if (cfg.keyExists(key))
			edit.putInt(key, cfg.getInt(key));
		else
			edit.remove(key);
	}
	*/

	/**
	 * Sanitizes a libretro core path.
	 * 
	 * @param path The path to the libretro core.
	 * 
	 * @return the sanitized libretro path.
	 */
	private static String sanitizeLibretroPath(String path)
	{
		String sanitized_name = path.substring(
				path.lastIndexOf('/') + 1,
				path.lastIndexOf('.'));
		sanitized_name = sanitized_name.replace("neon", "");
		sanitized_name = sanitized_name.replace("libretro_", "");

		return sanitized_name;
	}

	/**
	 * Gets a {@link SharedPreferences} instance containing current settings.
	 * 
	 * @param ctx the current {@link Context}.
	 * 
	 * @return A SharedPreference instance containing current settings.
	 */
	public static SharedPreferences getPreferences(Context ctx)
	{
		return PreferenceManager.getDefaultSharedPreferences(ctx);
	}

	/**
	 * Gets the optimal sampling rate for low-latency audio playback.
	 * 
	 * @param ctx the current {@link Context}.
	 * 
	 * @return the optimal sampling rate for low-latency audio playback in Hz.
	 */
	@TargetApi(17)
	private static int getLowLatencyOptimalSamplingRate(Context ctx)
	{
		AudioManager manager = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
		String value = manager.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE);

		if(value == null || value.isEmpty()) {
			return -1;
		}

		return Integer.parseInt(value);
	}

	/**
	 * Gets the optimal buffer size for low-latency audio playback.
	 * 
	 * @param ctx the current {@link Context}.
	 * 
	 * @return the optimal output buffer size in decimal PCM frames.
	 */
	@TargetApi(17)
	private static int getLowLatencyBufferSize(Context ctx)
	{
		AudioManager manager = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
		String value = manager.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER);

		if(value == null || value.isEmpty()) {
			return -1;
		}

		int buffersize = Integer.parseInt(value);
		Log.i(TAG, "Queried ideal buffer size (frames): " + buffersize);
		return buffersize;
	}

	/**
	 * Gets the optimal audio sampling rate.
	 * <p>
	 * On Android 4.2+ devices this will retrieve the optimal low-latency sampling rate,
	 * since Android 4.2 adds support for low latency audio in general.
	 * <p>
	 * On other devices, it simply returns the regular optimal sampling rate
	 * as returned by the hardware.
	 * 
	 * @param ctx The current {@link Context}.
	 * 
	 * @return the optimal audio sampling rate in Hz.
	 */
	private static int getOptimalSamplingRate(Context ctx)
	{
		int ret;
		if (Build.VERSION.SDK_INT >= 17)
			ret = getLowLatencyOptimalSamplingRate(ctx);
		else
			ret = AudioTrack.getNativeOutputSampleRate(AudioManager.STREAM_MUSIC);

		Log.i(TAG, "Using sampling rate: " + ret + " Hz");
		return ret;
	}
}
