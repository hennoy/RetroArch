package com.retroarch.browser.mainmenu;

import com.retroarch.BuildConfig;
import com.retroarch.R;
import com.retroarch.browser.preferences.util.UserPreferences;
import com.retroarch.browser.retroactivity.RetroActivityFuture;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.preference.PreferenceManager;
import android.provider.Settings;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Android launcher, storage-permission boundary and local game-library screen.
 */
public final class MainMenuActivity extends Activity
{
	private static final String TAG = "MainMenuActivity";
	private static final int REQUEST_CODE_ASK_MULTIPLE_PERMISSIONS = 124;
	private static final String LIBRARY_PREFERENCES = "game_library";
	private static final String CORE_PREFERENCE_PREFIX = "core:";
	private static final String FONT_ASSET = "pkg/chinese-fallback-font.ttf";

	private static final String[] CORE_LABELS = {
			"FBNeo（街机）",
			"FCEUmm（FC / NES）",
			"MAME 2003-Plus（街机）",
			"MAME 2010（街机）",
			"Nestopia（FC / NES）",
			"QuickNES（FC / NES）",
			"Snes9x（SFC / SNES）",
			"Snes9x 2005（SFC / SNES）",
			"Snes9x 2010（SFC / SNES）"
	};

	private static final String[] CORE_FILES = {
			"fbneo_libretro_android.so",
			"fceumm_libretro_android.so",
			"mame2003_plus_libretro_android.so",
			"mame2010_libretro_android.so",
			"nestopia_libretro_android.so",
			"quicknes_libretro_android.so",
			"snes9x_libretro_android.so",
			"snes9x2005_libretro_android.so",
			"snes9x2010_libretro_android.so"
	};

	public static String PACKAGE_NAME;

	private boolean checkPermissions;
	private boolean libraryVisible;
	private int scanGeneration;
	private GameListAdapter gameListAdapter;
	private ListView localGamesList;
	private ProgressBar localGamesProgress;
	private LinearLayout localGamesEmpty;
	private LinearLayout localGamesPanel;
	private LinearLayout cloudGamesPanel;
	private TextView localGamesSummary;
	private Button refreshGamesButton;
	private Button localTabButton;
	private Button cloudTabButton;

	public void showMessageOKCancel(String message, DialogInterface.OnClickListener onClickListener)
	{
		new AlertDialog.Builder(this).setMessage(message)
				.setPositiveButton("OK", onClickListener).setCancelable(false)
				.setNegativeButton("Cancel", null).create().show();
	}

	private boolean addPermission(List<String> permissionsList, String permission)
	{
		if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M
				&& checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED)
		{
			permissionsList.add(permission);
			return shouldShowRequestPermissionRationale(permission);
		}
		return true;
	}

	public void checkRuntimePermissions()
	{
		checkPermissions = false;

		if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R)
		{
			if (!Environment.isExternalStorageManager())
			{
				checkPermissions = true;
				showMessageOKCancel("RetroArch requires All Files Access permission to scan and load game ROMs from your storage.",
						new DialogInterface.OnClickListener()
						{
							@Override
							public void onClick(DialogInterface dialog, int which)
							{
								if (which != AlertDialog.BUTTON_POSITIVE)
									return;
								try
								{
									Intent intent = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
									intent.addCategory("android.intent.category.DEFAULT");
									intent.setData(Uri.parse(String.format("package:%s", getPackageName())));
									startActivityForResult(intent, REQUEST_CODE_ASK_MULTIPLE_PERMISSIONS);
								}
								catch (Exception e)
								{
									startActivityForResult(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
											REQUEST_CODE_ASK_MULTIPLE_PERMISSIONS);
								}
							}
						});
			}
		}
		else if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M)
		{
			List<String> permissionsNeeded = new ArrayList<String>();
			final List<String> permissionsList = new ArrayList<String>();

			if (!addPermission(permissionsList, Manifest.permission.READ_EXTERNAL_STORAGE))
				permissionsNeeded.add("Read External Storage");
			if (!addPermission(permissionsList, Manifest.permission.WRITE_EXTERNAL_STORAGE))
				permissionsNeeded.add("Write External Storage");

			if (!permissionsList.isEmpty())
			{
				checkPermissions = true;
				if (!permissionsNeeded.isEmpty())
				{
					StringBuilder message = new StringBuilder("You need to grant access to ");
					for (int i = 0; i < permissionsNeeded.size(); i++)
					{
						if (i > 0)
							message.append(", ");
						message.append(permissionsNeeded.get(i));
					}
					showMessageOKCancel(message.toString(), new DialogInterface.OnClickListener()
					{
						@Override
						public void onClick(DialogInterface dialog, int which)
						{
							if (which == AlertDialog.BUTTON_POSITIVE)
								requestPermissions(permissionsList.toArray(new String[permissionsList.size()]),
										REQUEST_CODE_ASK_MULTIPLE_PERMISSIONS);
						}
					});
				}
				else
				{
					requestPermissions(permissionsList.toArray(new String[permissionsList.size()]),
							REQUEST_CODE_ASK_MULTIPLE_PERMISSIONS);
				}
			}
		}

		if (!checkPermissions)
			showGameLibrary();
	}

	@Override
	protected void onResume()
	{
		super.onResume();
		if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R
				&& Environment.isExternalStorageManager() && checkPermissions)
		{
			checkPermissions = false;
			showGameLibrary();
		}
	}

	private void showGameLibrary()
	{
		if (libraryVisible)
			return;

		libraryVisible = true;
		setContentView(R.layout.activity_game_library);

		Typeface typeface = loadChineseTypeface();
		if (typeface != null)
			applyTypeface(getWindow().getDecorView(), typeface);

		localGamesList = (ListView) findViewById(R.id.local_games_list);
		localGamesProgress = (ProgressBar) findViewById(R.id.local_games_progress);
		localGamesEmpty = (LinearLayout) findViewById(R.id.local_games_empty);
		localGamesPanel = (LinearLayout) findViewById(R.id.local_games_panel);
		cloudGamesPanel = (LinearLayout) findViewById(R.id.cloud_games_panel);
		localGamesSummary = (TextView) findViewById(R.id.local_games_summary);
		refreshGamesButton = (Button) findViewById(R.id.refresh_games_button);
		localTabButton = (Button) findViewById(R.id.local_tab_button);
		cloudTabButton = (Button) findViewById(R.id.cloud_tab_button);

		gameListAdapter = new GameListAdapter(this, typeface);
		localGamesList.setAdapter(gameListAdapter);
		localGamesList.setOnItemClickListener(new AdapterView.OnItemClickListener()
		{
			@Override
			public void onItemClick(AdapterView<?> parent, View view, int position, long id)
			{
				openGame(gameListAdapter.getItem(position));
			}
		});

		refreshGamesButton.setOnClickListener(new View.OnClickListener()
		{
			@Override
			public void onClick(View view)
			{
				scanLocalGames();
			}
		});
		localTabButton.setOnClickListener(new View.OnClickListener()
		{
			@Override
			public void onClick(View view)
			{
				selectTab(false);
			}
		});
		cloudTabButton.setOnClickListener(new View.OnClickListener()
		{
			@Override
			public void onClick(View view)
			{
				selectTab(true);
			}
		});
		findViewById(R.id.open_retroarch_button).setOnClickListener(new View.OnClickListener()
		{
			@Override
			public void onClick(View view)
			{
				finalStartup();
			}
		});

		selectTab(false);
		scanLocalGames();
	}

	private Typeface loadChineseTypeface()
	{
		try
		{
			return Typeface.createFromAsset(getAssets(), FONT_ASSET);
		}
		catch (RuntimeException e)
		{
			Log.w(TAG, "Unable to load bundled Chinese font", e);
			return null;
		}
	}

	private void applyTypeface(View view, Typeface typeface)
	{
		if (view instanceof TextView)
		{
			TextView textView = (TextView) view;
			Typeface current = textView.getTypeface();
			textView.setTypeface(typeface, current != null ? current.getStyle() : Typeface.NORMAL);
		}
		if (view instanceof ViewGroup)
		{
			ViewGroup group = (ViewGroup) view;
			for (int i = 0; i < group.getChildCount(); i++)
				applyTypeface(group.getChildAt(i), typeface);
		}
	}

	private void selectTab(boolean cloudSelected)
	{
		localGamesPanel.setVisibility(cloudSelected ? View.GONE : View.VISIBLE);
		cloudGamesPanel.setVisibility(cloudSelected ? View.VISIBLE : View.GONE);

		localTabButton.setBackgroundResource(cloudSelected
				? R.drawable.game_library_tab_idle : R.drawable.game_library_tab_selected);
		cloudTabButton.setBackgroundResource(cloudSelected
				? R.drawable.game_library_tab_selected : R.drawable.game_library_tab_idle);
		localTabButton.setTextColor(Color.parseColor(cloudSelected ? "#AFC0CC" : "#10201F"));
		cloudTabButton.setTextColor(Color.parseColor(cloudSelected ? "#10201F" : "#AFC0CC"));
	}

	private void scanLocalGames()
	{
		final int generation = ++scanGeneration;
		refreshGamesButton.setEnabled(false);
		localGamesSummary.setText(R.string.game_library_scanning);
		localGamesProgress.setVisibility(View.VISIBLE);
		localGamesList.setVisibility(View.GONE);
		localGamesEmpty.setVisibility(View.GONE);

		new Thread(new Runnable()
		{
			@Override
			public void run()
			{
				List<GameEntry> scannedGames;
				boolean failed = false;
				try
				{
					scannedGames = LocalGameScanner.scan();
				}
				catch (RuntimeException e)
				{
					Log.e(TAG, "Local game scan failed", e);
					scannedGames = Collections.emptyList();
					failed = true;
				}

				final List<GameEntry> result = scannedGames;
				final boolean scanFailed = failed;
				runOnUiThread(new Runnable()
				{
					@Override
					public void run()
					{
						if (isFinishing() || generation != scanGeneration)
							return;
						refreshGamesButton.setEnabled(true);
						localGamesProgress.setVisibility(View.GONE);
						gameListAdapter.replaceGames(result);
						if (scanFailed)
						{
							localGamesSummary.setText(R.string.game_library_scan_failed);
							localGamesEmpty.setVisibility(View.VISIBLE);
							localGamesList.setVisibility(View.GONE);
						}
						else if (result.isEmpty())
						{
							localGamesSummary.setText(getString(R.string.game_library_game_count, 0));
							localGamesEmpty.setVisibility(View.VISIBLE);
							localGamesList.setVisibility(View.GONE);
						}
						else
						{
							localGamesSummary.setText(getString(R.string.game_library_game_count, result.size()));
							localGamesEmpty.setVisibility(View.GONE);
							localGamesList.setVisibility(View.VISIBLE);
						}
					}
				});
			}
		}, "retroarch-local-game-scan").start();
	}

	private void openGame(GameEntry game)
	{
		String coreFile = game.getSuggestedCoreFile();
		if (coreFile == null)
		{
			coreFile = getSharedPreferences(LIBRARY_PREFERENCES, MODE_PRIVATE)
					.getString(CORE_PREFERENCE_PREFIX + game.getFile().getAbsolutePath(), null);
		}

		if (coreFile == null)
		{
			showCorePicker(game);
			return;
		}
		launchGame(game, coreFile);
	}

	private void showCorePicker(final GameEntry game)
	{
		new AlertDialog.Builder(this)
				.setTitle(R.string.game_library_choose_core)
				.setItems(CORE_LABELS, new DialogInterface.OnClickListener()
				{
					@Override
					public void onClick(DialogInterface dialog, int which)
					{
						String coreFile = CORE_FILES[which];
						getSharedPreferences(LIBRARY_PREFERENCES, MODE_PRIVATE).edit()
								.putString(CORE_PREFERENCE_PREFIX + game.getFile().getAbsolutePath(), coreFile)
								.apply();
						launchGame(game, coreFile);
					}
				})
				.setNegativeButton(android.R.string.cancel, null)
				.show();
	}

	private void launchGame(GameEntry game, String coreFile)
	{
		File core = new File(getApplicationInfo().dataDir + "/cores", coreFile);
		if (!core.isFile())
		{
			Toast.makeText(this, getString(R.string.game_library_missing_core, coreFile), Toast.LENGTH_LONG).show();
			return;
		}

		Intent retro = new Intent(this, RetroActivityFuture.class);
		retro.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
		startRetroActivity(this, retro, game.getFile().getAbsolutePath(), core.getAbsolutePath(),
				UserPreferences.getDefaultConfigPath(this),
				Settings.Secure.getString(getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD),
				getApplicationInfo().dataDir, getApplicationInfo().sourceDir);
		startActivity(retro);
	}

	/** Opens the original native RetroArch interface without closing the game library. */
	public void finalStartup()
	{
		Intent retro = new Intent(this, RetroActivityFuture.class);
		if (RetroActivityFuture.isRunning)
		{
			retro.setFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
		}
		else
		{
			retro.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
			SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(this);
			startRetroActivity(this, retro, null,
					prefs.getString("libretro_path", getApplicationInfo().dataDir + "/cores/"),
					UserPreferences.getDefaultConfigPath(this),
					Settings.Secure.getString(getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD),
					getApplicationInfo().dataDir, getApplicationInfo().sourceDir);
		}
		startActivity(retro);
	}

	@Override
	public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults)
	{
		if (requestCode != REQUEST_CODE_ASK_MULTIPLE_PERMISSIONS)
		{
			super.onRequestPermissionsResult(requestCode, permissions, grantResults);
			return;
		}

		boolean allGranted = true;
		for (int i = 0; i < grantResults.length; i++)
		{
			boolean granted = grantResults[i] == PackageManager.PERMISSION_GRANTED;
			Log.i(TAG, "Permission: " + permissions[i] + (granted ? " was granted." : " was not granted."));
			allGranted &= granted;
		}

		if (allGranted)
		{
			checkPermissions = false;
			showGameLibrary();
		}
		else
		{
			checkRuntimePermissions();
		}
	}

	public static void startRetroActivity(Context ctx, Intent retro, String contentPath, String corePath,
			String configFilePath, String imePath, String dataDirPath, String dataSourcePath)
	{
		if (contentPath != null)
			retro.putExtra("ROM", contentPath);
		retro.putExtra("LIBRETRO", corePath);
		retro.putExtra("CONFIGFILE", configFilePath);
		retro.putExtra("IME", imePath);
		retro.putExtra("DATADIR", dataDirPath);
		retro.putExtra("APK", dataSourcePath);

		String external;
		if (BuildConfig.PLAY_STORE_BUILD)
		{
			File[] mediaDirs = ctx.getExternalMediaDirs();
			if (mediaDirs != null && mediaDirs.length > 0 && mediaDirs[0] != null)
			{
				File dir = mediaDirs[0];
				if (!dir.exists())
					dir.mkdirs();
				external = dir.getAbsolutePath();
			}
			else
			{
				external = Environment.getExternalStorageDirectory().getAbsolutePath()
						+ "/Android/data/" + PACKAGE_NAME + "/files";
			}
		}
		else
		{
			external = Environment.getExternalStorageDirectory().getAbsolutePath();
		}

		retro.putExtra("SDCARD", external);
		retro.putExtra("EXTERNAL", external);
	}

	@Override
	public void onCreate(Bundle savedInstanceState)
	{
		super.onCreate(savedInstanceState);
		PACKAGE_NAME = getPackageName();
		setVolumeControlStream(AudioManager.STREAM_MUSIC);
		UserPreferences.updateConfigFile(this);

		if (BuildConfig.PLAY_STORE_BUILD)
			showGameLibrary();
		else
			checkRuntimePermissions();
	}
}
