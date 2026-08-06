package com.retroarch.browser.mainmenu;

import com.retroarch.R;

import android.content.Context;
import android.graphics.Typeface;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

final class GameListAdapter extends BaseAdapter
{
	private final LayoutInflater inflater;
	private final Typeface typeface;
	private final List<GameEntry> games = new ArrayList<GameEntry>();

	GameListAdapter(Context context, Typeface typeface)
	{
		inflater = LayoutInflater.from(context);
		this.typeface = typeface;
	}

	void replaceGames(List<GameEntry> newGames)
	{
		games.clear();
		games.addAll(newGames);
		notifyDataSetChanged();
	}

	@Override
	public int getCount()
	{
		return games.size();
	}

	@Override
	public GameEntry getItem(int position)
	{
		return games.get(position);
	}

	@Override
	public long getItemId(int position)
	{
		return position;
	}

	@Override
	public View getView(int position, View convertView, ViewGroup parent)
	{
		ViewHolder holder;
		if (convertView == null)
		{
			convertView = inflater.inflate(R.layout.item_local_game, parent, false);
			holder = new ViewHolder();
			holder.title = (TextView) convertView.findViewById(R.id.local_game_title);
			holder.path = (TextView) convertView.findViewById(R.id.local_game_path);
			holder.system = (TextView) convertView.findViewById(R.id.local_game_system);
			if (typeface != null)
			{
				holder.title.setTypeface(typeface, Typeface.BOLD);
				holder.path.setTypeface(typeface);
				holder.system.setTypeface(typeface);
			}
			convertView.setTag(holder);
		}
		else
		{
			holder = (ViewHolder) convertView.getTag();
		}

		GameEntry game = getItem(position);
		holder.title.setText(game.getDisplayName());
		holder.path.setText(game.getDirectoryPath());
		holder.system.setText(game.getSystemLabel());
		return convertView;
	}

	private static final class ViewHolder
	{
		TextView title;
		TextView path;
		TextView system;
	}
}
